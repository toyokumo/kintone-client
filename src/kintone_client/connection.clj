(ns kintone-client.connection
  "Connection object has connection information to call kintone API"
  (:require
   [cheshire.core :as json]
   [clj-http.client :as client]
   [clojure.core.async :refer [chan put! thread]]
   [clojure.string :as str]
   [kintone-client.protocols :as pt]
   [kintone-client.types :as t])
  (:import
   (clojure.lang
    ExceptionInfo)
   (java.lang
    Exception)
   (org.apache.http.entity.mime
    HttpMultipartMode)))

(def ^:dynamic ^:private *default-req*
  "Default request parameters."
  {:accept :json
   :content-type :json
   :async? true
   :as :json
   :coerce :unexceptional
   :connection-timeout (* 1000 10)
   :socket-timeout (* 1000 30)})

(defn- default-handler [channel res]
  (put! channel (t/->KintoneResponse (:body res) nil)))

(defn- wrap-handler [handler channel]
  (fn [res]
    (put! channel (t/->KintoneResponse (handler res) nil))))

(defn- ->handler [handler channel]
  (if handler
    (wrap-handler handler channel)
    (partial default-handler channel)))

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
                   (json/parse-string body true)
                   body)})

    (instance? Exception err)
    {:status -1
     :status-text (.getMessage err)
     :response err}

    :else
    err))

(defn- default-err-handler [channel err]
  (put! channel (t/->KintoneResponse nil (format-err err))))

(defn- wrap-error-handler [error-handler channel]
  (fn [err]
    (put! channel (t/->KintoneResponse nil (error-handler err)))))

(defn- ->error-handler [error-handler channel]
  (if error-handler
    (wrap-error-handler error-handler channel)
    (partial default-err-handler channel)))

(defn- build-req
  [{:keys [auth connection-timeout socket-timeout headers]} req]
  (cond-> (assoc *default-req*
                 :headers (merge (pt/-header auth)
                                 headers
                                 (:headers req)))
    connection-timeout (assoc :connection-timeout connection-timeout)
    socket-timeout (assoc :socket-timeout socket-timeout)
    (:params req) (assoc :form-params (:params req))))

(defn- build-get-req [conn req]
  (let [params (:params req)]
    (cond-> (dissoc (build-req conn req) :form-params :content-type)
      params (assoc :query-params params))))

(defn- post-as-get [req]
  (assoc-in req [:headers "X-HTTP-Method-Override"] "GET"))

(defrecord Connection
  [auth domain guest-space-id
   handler error-handler
   connection-timeout socket-timeout
   headers]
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
      (let [c (chan)
            req (build-get-req this req)]
        (client/get url req (->handler handler c) (->error-handler error-handler c))
        c)))
  (-post [this url req]
    (let [c (chan)
          req (build-req this req)]
      (client/post url req (->handler handler c) (->error-handler error-handler c))
      c))
  (-put [this url req]
    (let [c (chan)
          req (build-req this req)]
      (client/put url req (->handler handler c) (->error-handler error-handler c))
      c))
  (-delete [this url req]
    (let [c (chan)
          req (build-req this req)]
      (client/delete url req (->handler handler c) (->error-handler error-handler c))
      c))
  (-get-blob [this url req]
    (let [c (chan)
          req (post-as-get req)
          req (-> (build-req this req)
                  (dissoc :accept :coerce)
                  (assoc :as (or (:as req) :byte-array)))]
      (client/post url req (->handler handler c) (->error-handler error-handler c))
      c))
  (-multipart-post [this url req]
    (let [c (chan)
          req (-> (build-req this req)
                  (dissoc :content-type :async?)
                  (assoc :multipart-mode HttpMultipartMode/BROWSER_COMPATIBLE)
                  (assoc :multipart-charset "UTF-8")
                  (assoc :multipart (:multipart req)))]
      (thread
        (let [handler (->handler handler c)
              error-handler (->error-handler error-handler c)]
          (try
            (handler (client/post url req))
            (catch ExceptionInfo e
              (error-handler e))
            (catch Exception e
              (error-handler e)))))
      c)))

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

  :socket-timeout - The time to wait for getting data
                    after the connection established.
                    integer, milliseconds
                    optional, default 30s

  :headers - map, optional"
  [{:keys [auth domain guest-space-id
           handler error-handler
           connection-timeout socket-timeout
           headers]}]
  (->Connection auth domain guest-space-id
                handler error-handler
                connection-timeout socket-timeout
                headers))
