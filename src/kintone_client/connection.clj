(ns kintone-client.connection
  "Connection object has connection information to call kintone API"
  (:require
   [cheshire.core :as json]
   [clj-http.client :as client]
   [clj-http.conn-mgr :as conn-mgr]
   [clj-http.util :as http-util]
   [clojure.core.async :as async]
   [clojure.string :as str]
   [kintone-client.constant.path.record :as path.record]
   [kintone-client.protocols :as pt]
   [kintone-client.types :as t])
  (:import
   (clojure.lang
    ExceptionInfo)
   (java.io
    ByteArrayInputStream
    IOException
    InputStream)
   (java.lang
    Exception)
   (java.util.concurrent
    TimeUnit)
   (org.apache.http.entity.mime
    HttpMultipartMode)
   (org.apache.http.impl.conn
    PoolingHttpClientConnectionManager)))

(defn- no-retry
  "Never retry automatically, so a request is sent to kintone at most once."
  [_ex _count _context]
  false)

(def ^:dynamic ^:private *default-req*
  "Default request parameters."
  {:accept :json
   :content-type :json
   :as :json
   :coerce :unexceptional
   :retry-handler no-retry
   :connection-timeout (* 1000 10)
   ;; The time to wait for a connection from the pool when all of them are in use.
   ;; A request in progress ends within the socket timeout, so a connection
   ;; becomes free within the same time.
   :connection-request-timeout (* 1000 30)
   :socket-timeout (* 1000 30)})

(defn- format-err [err]
  (cond
    (instance? ExceptionInfo err)
    (let [{:keys [status headers body]} (ex-data err)]
      {:status status
       :status-text (str status)
       ;; kintone API sometimes returns HTML, for example basic authentication fails
       :response (if (some-> (get headers "Content-Type")
                             str/lower-case
                             (str/starts-with? "application/json"))
                   ;; The body is a byte array when a file download fails
                   (json/parse-string (if (bytes? body) (String. ^bytes body "UTF-8") body) true)
                   body)})

    (instance? Exception err)
    {:status -1
     :status-text (.getMessage ^Exception err)
     :response err}

    :else
    err))

(defn- close-body
  "Closes the body when it is a stream, so that it does not hold a connection."
  [{:keys [body]}]
  (when (instance? InputStream body)
    (try
      (.close ^InputStream body)
      (catch IOException _ nil))))

(defn- ->response [handler res]
  (t/->KintoneResponse (if handler
                         (try
                           (handler res)
                           (catch Throwable e
                             ;; Nobody else can close the body any more.
                             (close-body res)
                             (throw e)))
                         (:body res))
                       nil))

(defn- ->error-response [error-handler err]
  (t/->KintoneResponse nil (if error-handler (error-handler err) (format-err err))))

(def ^:private idle-timeout-seconds
  "kintone closes a connection that has been idle for a little over a minute,
  so idle connections are dropped before that."
  60)

(defn make-connection-pool
  "Makes a connection pool to pass to new-connection as :connection-pool.
  Use this when the pool shared by default does not fit, for example to give
  some connection objects a pool of their own or to use a client certificate
  (:keystore, :keystore-type and :keystore-pass).

  opts is a map of the options of clj-http.conn-mgr/make-reusable-conn-manager.
  They are all optional. The following have a default value suited to kintone.

  :timeout - Lifetime of a connection.
             integer, seconds
             default 300

  :default-per-route - Max connections per domain.
                       kintone accepts up to 100 concurrent requests per domain,
                       so the default never makes a request wait below that limit.
                       integer
                       default 100

  :threads - Max connections in total. Despite its name, this is not a number of
             threads: the pool starts no thread.
             integer
             default 1000

  A connection is reused only for the same domain, and is closed
  when it has been idle for 60 seconds.
  The pool has no thread of its own. Call close-connection-pool
  to close its connections when it is no longer used."
  (^PoolingHttpClientConnectionManager []
   (make-connection-pool {}))
  (^PoolingHttpClientConnectionManager [opts]
   (conn-mgr/make-reusable-conn-manager
    (merge {:timeout 300
            :default-per-route 100
            :threads 1000}
           opts))))

(defn close-connection-pool
  "Closes a pool made by make-connection-pool and all its connections.
  A request sent through a closed pool fails with :status -1.
  The pool shared by default lives as long as the process and cannot be closed."
  [^PoolingHttpClientConnectionManager pool]
  (conn-mgr/shutdown-manager pool))

(defonce ^{:private true
           :doc "The connection pool shared by all connections. It is created on first use,
  and never when every connection is given its own pool or none.
  It has no thread of its own and lives as long as the process,
  so it is never shut down."}
  default-pool
  (delay (make-connection-pool)))

(defn- pool-of
  "Returns the pool a connection sends requests through, or nil when it uses none."
  ^PoolingHttpClientConnectionManager [{:keys [connection-pool]}]
  (cond
    (false? connection-pool) nil
    (nil? connection-pool) @default-pool
    :else connection-pool))

(defn- read-request?
  "Whether a request only reads, so sending it twice changes nothing.
  Getting records by a cursor is not one: every call moves the cursor forward,
  so sending it twice would skip records."
  [f url req]
  (and (or (= f client/get)
           (= "GET" (get-in req [:headers "X-HTTP-Method-Override"])))
       (not (str/ends-with? url path.record/cursor))))

(defn- resendable?
  "A multipart content given as a stream can be read only once."
  [req]
  (not-any? #(instance? InputStream (:content %)) (:multipart req)))

(defn- retry-status?
  "Whether a request that failed with the status may succeed when it is sent again.
  429 (too many concurrent requests) and 503 are returned before kintone processes
  the request, so any request is sent again.
  502 and 504 can be returned after kintone processed it,
  so only a request that reads is sent again."
  [status read?]
  (or (contains? #{429 503} status)
      (and read? (contains? #{502 504} status))))

(defn- retry-interval-ms
  "1, 2, 4, 8 and then 10 seconds."
  [retried]
  (min 10000 (* 1000 (bit-shift-left 1 (min retried 4)))))

(defn- sleep [ms]
  (Thread/sleep (long ms)))

(defn- send-request
  "Sends a blocking request on an I/O thread (a virtual thread on Java 21+).
  Returns a channel that receives a KintoneResponse and then closes."
  [{:keys [handler error-handler retry-count] :as conn} f url req]
  (let [pool (pool-of conn)
        req (cond-> req
              pool (assoc :connection-manager pool))
        retry-count (if (resendable? req) (or retry-count 0) 0)
        read? (read-request? f url req)]
    (async/io-thread
     (try
       (when pool
         ;; The pool closes an idle connection only when it is asked to.
         ;; Without this, connections to domains that are not requested again stay open.
         (.closeIdleConnections pool idle-timeout-seconds TimeUnit/SECONDS))
       (loop [retried 0]
         ;; clj-http throws an exception when the status is 400 or above.
         (let [res (try
                     (f url req)
                     (catch ExceptionInfo e
                       (if (and (< retried retry-count)
                                (retry-status? (:status (ex-data e)) read?))
                         ::retry
                         (throw e))))]
           (if (= ::retry res)
             (do
               ;; This blocks only the thread of this request.
               (sleep (retry-interval-ms retried))
               (recur (inc retried)))
             (->response handler res))))
       (catch Exception e
         (->error-response error-handler e))))))

(defn- build-req
  [{:keys [auth connection-timeout socket-timeout headers connection-request-timeout]} req]
  (cond-> (assoc *default-req*
                 :headers (merge (pt/-header auth)
                                 headers
                                 (:headers req)))
    connection-timeout (assoc :connection-timeout connection-timeout)
    connection-request-timeout (assoc :connection-request-timeout connection-request-timeout)
    socket-timeout (assoc :socket-timeout socket-timeout)
    (:params req) (assoc :form-params (:params req))))

(defn- build-get-req [conn req]
  (let [params (:params req)]
    (cond-> (dissoc (build-req conn req) :form-params :content-type)
      params (assoc :query-params params))))

(defn- post-as-get [req]
  (assoc-in req [:headers "X-HTTP-Method-Override"] "GET"))

(defn- post-buffered
  "The whole body is read before the connection goes back to the pool,
  so a stream or a reader never holds a connection.
  It also lets a JSON error response be read as bytes."
  [url req]
  (let [res (client/post url (assoc req :as :byte-array))]
    (if-let [body (:body res)]
      (client/coerce-response-body req (assoc res :body (ByteArrayInputStream. body)))
      res)))

(defn- post-lazy-stream
  "The body is a stream that reads from the connection,
  which goes back to the pool when the stream is closed.
  The body of an error response is read completely here,
  because the caller gets no stream to close."
  [url req]
  (try
    (client/post url (assoc req :as :stream))
    (catch ExceptionInfo e
      (let [{:keys [body] :as data} (ex-data e)]
        (throw (if (instance? InputStream body)
                 (ex-info (ex-message e)
                          ;; This closes the stream too.
                          (assoc data :body (http-util/force-byte-array body))
                          e)
                 e))))))

(defn- post-blob [url req]
  (case (:as req)
    (:stream :reader) (post-buffered url req)
    :lazy-stream (post-lazy-stream url req)
    (client/post url req)))

(defrecord Connection
  [auth domain guest-space-id
   handler error-handler
   connection-timeout socket-timeout
   headers connection-pool connection-request-timeout retry-count]
  pt/IRequest
  (-path [_ path]
    (if guest-space-id
      (str "/k/guest/" guest-space-id path)
      (str "/k" path)))
  (-url [this path]
    (str "https://" domain (pt/-path this path)))
  (-user-api-url [_ path]
    (str "https://" domain path))
  (-get [this url req]
    ;; Use POST method to pass the URL bytes limitation in kintone API.
    ;; User API does not support 'post-as-get' request.
    (if (str/includes? url "/k/")
      (pt/-post this url (post-as-get req))
      (send-request this client/get url (build-get-req this req))))
  (-post [this url req]
    (send-request this client/post url (build-req this req)))
  (-put [this url req]
    (send-request this client/put url (build-req this req)))
  (-delete [this url req]
    (send-request this client/delete url (build-req this req)))
  (-get-blob [this url req]
    (let [req (post-as-get req)
          req (-> (build-req this req)
                  (dissoc :accept :coerce)
                  (assoc :as (or (:as req) :byte-array)))]
      (send-request this post-blob url req)))
  (-multipart-post [this url req]
    (let [req (-> (build-req this req)
                  (dissoc :content-type)
                  (assoc :multipart-mode HttpMultipartMode/BROWSER_COMPATIBLE)
                  (assoc :multipart-charset "UTF-8")
                  (assoc :multipart (:multipart req)))]
      (send-request this client/post url req))))

(defn new-connection
  "Make a new connection object.

  :auth - kintone-client.authentication/Auth object
          required

  :domain - kintone domain name string
            required
            e.g. sample.kintone.com or sample.cybozu.com, etc..

  :guest-space-id - kintone guest space id
                    integer, optional

  :handler - The handler function for successful operation should accept a single parameter
             which is the response. If you do not provide this,
             the default-handler above will be called instead.
             The value it returns will put into the channel, which is the return value.
             function, optional

  :error-handler - The handler function for error operation should accept a single parameter
                   which is the response. If you do not provide this,
                   the default-error-handler above will be called instead.
                   The value it returns will put into the channel, which is the return value.
                   function, optional

  See: https://github.com/dakrone/clj-http

  :connection-timeout - The time to wait for establishing
                        the connection with the remote host.
                        integer, milliseconds
                        optional, default 10s

  :connection-request-timeout - The time to wait for a connection from the pool
                                when all connections to the domain are in use.
                                It has no effect when :connection-pool is false.
                                integer, milliseconds
                                optional, default 30s

  :socket-timeout - The time to wait for getting data
                    after the connection established.
                    integer, milliseconds
                    optional, default 30s

  :headers - map, optional

  :connection-pool - Connections to kintone are kept alive and reused
                     through a pool shared by all connection objects.
                     Pass a pool made by make-connection-pool to use it instead,
                     or false to open a new connection for every request.
                     optional, default the shared pool

  :retry-count - How many times a request is sent again when it fails with
                 an HTTP status that it may succeed after: 429 and 503 for
                 every request, and also 502 and 504 for a request that reads,
                 except getting records by a cursor.
                 The request is sent again after 1, 2, 4, 8 and then 10 seconds.
                 A failure without an HTTP status, such as a timeout, and
                 a file upload from a stream are not sent again.
                 integer
                 optional, default 0"
  [{:keys [auth domain guest-space-id
           handler error-handler
           connection-timeout socket-timeout
           headers connection-pool connection-request-timeout retry-count]}]
  (when-not (or (nil? connection-pool)
                (false? connection-pool)
                (instance? PoolingHttpClientConnectionManager connection-pool))
    (throw (IllegalArgumentException.
            ":connection-pool must be a pool made by make-connection-pool or false")))
  (when-not (or (nil? retry-count)
                (nat-int? retry-count))
    (throw (IllegalArgumentException.
            ":retry-count must be zero or a positive integer")))
  (->Connection auth domain guest-space-id
                handler error-handler
                connection-timeout socket-timeout
                headers connection-pool connection-request-timeout retry-count))
