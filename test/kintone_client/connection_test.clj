(ns kintone-client.connection-test
  (:require
   [clj-http.client :as client]
   [clj-http.conn-mgr :as conn-mgr]
   [clojure.core.async :as async]
   [clojure.test :refer [deftest is testing]]
   [kintone-client.authentication :as auth]
   [kintone-client.connection :refer [close-connection-pool make-connection-pool new-connection]]
   [kintone-client.protocols :as pt]
   [kintone-client.types :as t])
  (:import
   (com.sun.net.httpserver
    HttpHandler
    HttpServer)
   (java.io
    IOException
    InputStream)
   (java.net
    InetAddress
    InetSocketAddress)
   (java.util.concurrent
    TimeUnit)
   (org.apache.http
    HttpHost)
   (org.apache.http.conn.routing
    HttpRoute)
   (org.apache.http.entity.mime
    HttpMultipartMode)))

(def ^:private auth
  (auth/new-auth {:api-token "TestApiToken"}))

(def ^:private no-retry
  @#'kintone-client.connection/no-retry)

(deftest new-connection-test
  (is (= {:auth auth
          :domain "sample.kintone.com"
          :guest-space-id nil
          :handler nil
          :error-handler nil
          :connection-timeout nil
          :socket-timeout nil
          :headers nil
          :connection-pool nil
          :connection-request-timeout nil
          :retry-count nil}
         (into {} (new-connection {:auth auth
                                   :domain "sample.kintone.com"}))))

  (is (= {:auth auth
          :domain "sample.kintone.com"
          :guest-space-id nil
          :handler println
          :error-handler prn
          :connection-timeout nil
          :socket-timeout nil
          :headers nil
          :connection-pool nil
          :connection-request-timeout nil
          :retry-count nil}
         (into {} (new-connection {:auth auth
                                   :domain "sample.kintone.com"
                                   :handler println
                                   :error-handler prn})))))

(deftest -path-test
  (is (= "/k/mypath"
         (pt/-path (new-connection {:auth auth
                                    :domain "sample.kintone.com"})
                   "/mypath"))
      "Not in guest space")

  (is (= "/k/guest/2/mypath"
         (pt/-path (new-connection {:auth auth
                                    :domain "sample.kintone.com"
                                    :guest-space-id 2})
                   "/mypath"))
      "In guest space"))

(deftest -url-test
  (is (= "https://sample.kintone.com/k/mypath"
         (pt/-url (new-connection {:auth auth
                                   :domain "sample.kintone.com"})
                  "/mypath"))
      "Not in guest space")

  (is (= "https://guest.kintone.com/k/guest/2/mypath"
         (pt/-url (new-connection {:auth auth
                                   :domain "guest.kintone.com"
                                   :guest-space-id 2})
                  "/mypath"))
      "In guest space"))

(deftest -user-api-url-test
  (is (= "https://sample.kintone.com/mypath"
         (pt/-user-api-url (new-connection {:auth auth
                                            :domain "sample.kintone.com"})
                           "/mypath"))
      "Not in guest space")

  (is (= "https://guest.kintone.com/mypath"
         (pt/-user-api-url (new-connection {:auth auth
                                            :domain "guest.kintone.com"
                                            :guest-space-id 2})
                           "/mypath"))
      "In guest space"))

(def ^:private conn
  ;; Without the pool, a request map has no :connection-manager
  ;; and can be compared as a value.
  (new-connection {:auth auth
                   :domain "sample.kintone.com"
                   :connection-pool false}))

(def ^:private url
  (pt/-url conn "/mypath"))

(def ^:private user-api-url
  (pt/-user-api-url conn "/mypath"))

(deftest -get-test
  (testing "Positive"
    (testing "default-handler"
      (with-redefs [client/post (fn [_url req]
                                  {:body req})]
        (is (= (t/->KintoneResponse
                {:headers {"X-Cybozu-API-Token" "TestApiToken"
                           "X-HTTP-Method-Override" "GET"}
                 :accept :json
                 :content-type :json
                 :as :json
                 :coerce :unexceptional
                 :retry-handler no-retry
                 :connection-timeout 10000
                 :connection-request-timeout 30000
                 :socket-timeout 30000
                 :form-params {:id 1}}
                nil)
               (async/<!! (pt/-get conn url {:params {:id 1}}))))))

    (testing "default-handler-user-api"
      (with-redefs [client/get (fn [_url req]
                                 {:body req})]
        (is (= (t/->KintoneResponse
                {:headers {"X-Cybozu-API-Token" "TestApiToken"}
                 :accept :json
                 :as :json
                 :coerce :unexceptional
                 :retry-handler no-retry
                 :connection-timeout 10000
                 :connection-request-timeout 30000
                 :socket-timeout 30000
                 :query-params {:id 1}}
                nil)
               (async/<!! (pt/-get conn user-api-url {:params {:id 1}}))))))

    (testing "custom handler"
      (with-redefs [client/post (fn [_url req]
                                  {:body req})]
        (is (= (t/->KintoneResponse
                {:body {:headers {"X-Cybozu-API-Token" "TestApiToken"
                                  "X-HTTP-Method-Override" "GET"}
                        :accept :json
                        :content-type :json
                        :as :json
                        :coerce :unexceptional
                        :retry-handler no-retry
                        :connection-timeout 10000
                        :connection-request-timeout 30000
                        :socket-timeout 30000
                        :form-params {:id 1}}}
                nil)
               (async/<!! (pt/-get (assoc conn :handler identity)
                                   url
                                   {:params {:id 1}}))))))

    (testing "custom handler user api"
      (with-redefs [client/get (fn [_url req]
                                 {:body req})]
        (is (= (t/->KintoneResponse
                {:body {:headers {"X-Cybozu-API-Token" "TestApiToken"}
                        :accept :json
                        :as :json
                        :coerce :unexceptional
                        :retry-handler no-retry
                        :connection-timeout 10000
                        :connection-request-timeout 30000
                        :socket-timeout 30000
                        :query-params {:id 1}}}
                nil)
               (async/<!! (pt/-get (assoc conn :handler identity)
                                   user-api-url
                                   {:params {:id 1}})))))))

  (testing "Negative"
    (testing "ExceptionInfo"
      (testing "JSON response"
        (with-redefs [client/post
                      (fn [_url _req]
                        (throw (ex-info "Test error"
                                        {:status 400
                                         :headers {"Content-Type" "application/json; charset=utf-8"}
                                         :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response {:message "Something bad happen"}})
                 (async/<!! (pt/-get conn url {:params {:id 1}}))))))

      (testing "JSON response user api"
        (with-redefs [client/get
                      (fn [_url _req]
                        (throw (ex-info "Test error"
                                        {:status 400
                                         :headers {"Content-Type" "application/json; charset=utf-8"}
                                         :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response {:message "Something bad happen"}})
                 (async/<!! (pt/-get conn user-api-url {:params {:id 1}}))))))

      (testing "HTML response"
        (with-redefs [client/post
                      (fn [_url _req]
                        (throw (ex-info "Test error"
                                        {:status 400
                                         :headers {"Content-Type" "text/html; charset=utf-8"}
                                         :body "<!DOCTYPE html><html></html>"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response "<!DOCTYPE html><html></html>"})
                 (async/<!! (pt/-get conn url {:params {:id 1}}))))))

      (testing "HTML response user api"
        (with-redefs [client/get
                      (fn [_url _req]
                        (throw (ex-info "Test error"
                                        {:status 400
                                         :headers {"Content-Type" "text/html; charset=utf-8"}
                                         :body "<!DOCTYPE html><html></html>"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response "<!DOCTYPE html><html></html>"})
                 (async/<!! (pt/-get conn user-api-url {:params {:id 1}}))))))

      (testing "custom error-handler"
        (with-redefs [client/post
                      (fn [_url _req]
                        (throw (ex-info "Test error"
                                        {:status 400
                                         :headers {"Content-Type" "application/json; charset=utf-8"}
                                         :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  "{\"message\":\"Something bad happen\"}")
                 (async/<!! (pt/-get (assoc conn :error-handler (fn [err] (:body (ex-data err))))
                                     url
                                     {:params {:id 1}}))))))

      (testing "custom error-handler user api"
        (with-redefs [client/get
                      (fn [_url _req]
                        (throw (ex-info "Test error"
                                        {:status 400
                                         :headers {"Content-Type" "application/json; charset=utf-8"}
                                         :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  "{\"message\":\"Something bad happen\"}")
                 (async/<!! (pt/-get (assoc conn :error-handler (fn [err] (:body (ex-data err))))
                                     user-api-url
                                     {:params {:id 1}})))))))

    (testing "Exception"
      (with-redefs [client/post
                    (fn [_url _req]
                      (throw (Exception. "Test error")))]
        (let [{:keys [status status-text response]}
              (:err (async/<!! (pt/-get conn url {:params {:id 1}})))]
          (is (= status -1))
          (is (= status-text "Test error"))
          (is (= (type response) Exception)))))

    (testing "Exception user api"
      (with-redefs [client/get
                    (fn [_url _req]
                      (throw (Exception. "Test error")))]
        (let [{:keys [status status-text response]}
              (:err (async/<!! (pt/-get conn user-api-url {:params {:id 1}})))]
          (is (= status -1))
          (is (= status-text "Test error"))
          (is (= (type response) Exception)))))))

(deftest -post-test
  (testing "Positive"
    (with-redefs [client/post (fn [_url req]
                                {:body req})]
      (is (= (t/->KintoneResponse
              {:headers {"X-Cybozu-API-Token" "TestApiToken"}
               :accept :json
               :content-type :json
               :as :json
               :coerce :unexceptional
               :retry-handler no-retry
               :connection-timeout 10000
               :connection-request-timeout 30000
               :socket-timeout 30000
               :form-params {:id 1}}
              nil)
             (async/<!! (pt/-post conn url {:params {:id 1}}))))))

  (testing "Positive but custom handler"
    (with-redefs [client/post (fn [_url req]
                                {:body req})]
      (is (= (t/->KintoneResponse
              {:id 1}
              nil)
             (async/<!! (pt/-post (assoc conn :handler (comp :form-params :body))
                                  url
                                  {:params {:id 1}}))))))

  (testing "Negative"
    (testing "ExceptionInfo"
      (testing "JSON response"
        (with-redefs [client/post
                      (fn [_url _req]
                        (throw (ex-info "Test error"
                                        {:status 400
                                         :headers {"Content-Type" "application/json; charset=utf-8"}
                                         :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response {:message "Something bad happen"}})
                 (async/<!! (pt/-post conn url {:params {:id 1}}))))))

      (testing "HTML response"
        (with-redefs [client/post
                      (fn [_url _req]
                        (throw (ex-info "Test error"
                                        {:status 400
                                         :headers {"Content-Type" "text/html; charset=utf-8"}
                                         :body "<!DOCTYPE html><html></html>"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response "<!DOCTYPE html><html></html>"})
                 (async/<!! (pt/-post conn url {:params {:id 1}}))))))

      (testing "custom error-handler"
        (with-redefs [client/post
                      (fn [_url _req]
                        (throw (ex-info "Test error"
                                        {:status 400
                                         :headers {"Content-Type" "text/html; charset=utf-8"}
                                         :body "<!DOCTYPE html><html></html>"})))]
          (is (= (t/->KintoneResponse
                  nil
                  "<!DOCTYPE html><html></html>")
                 (async/<!! (pt/-post (assoc conn :error-handler (fn [err] (:body (ex-data err))))
                                      url
                                      {:params {:id 1}})))))))

    (testing "Exception"
      (with-redefs [client/post
                    (fn [_url _req]
                      (throw (Exception. "Test error")))]
        (let [{:keys [status status-text response]}
              (:err (async/<!! (pt/-post conn url {:params {:id 1}})))]
          (is (= status -1))
          (is (= status-text "Test error"))
          (is (= (type response) Exception)))))))

(deftest -put-test
  (testing "Positive"
    (with-redefs [client/put (fn [_url req]
                               {:body req})]
      (is (= (t/->KintoneResponse
              {:headers {"X-Cybozu-API-Token" "TestApiToken"}
               :accept :json
               :content-type :json
               :as :json
               :coerce :unexceptional
               :retry-handler no-retry
               :connection-timeout 10000
               :connection-request-timeout 30000
               :socket-timeout 30000
               :form-params {:id 1}}
              nil)
             (async/<!! (pt/-put conn url {:params {:id 1}}))))))

  (testing "Positive but custom handler"
    (with-redefs [client/put (fn [_url req]
                               {:body req})]
      (is (= (t/->KintoneResponse
              {:id 1}
              nil)
             (async/<!! (pt/-put (assoc conn :handler (comp :form-params :body))
                                 url
                                 {:params {:id 1}}))))))

  (testing "Negative"
    (testing "ExceptionInfo"
      (testing "JSON response"
        (with-redefs [client/put
                      (fn [_url _req]
                        (throw (ex-info "Test error"
                                        {:status 400
                                         :headers {"Content-Type" "application/json; charset=utf-8"}
                                         :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response {:message "Something bad happen"}})
                 (async/<!! (pt/-put conn url {:params {:id 1}}))))))

      (testing "HTML response"
        (with-redefs [client/put
                      (fn [_url _req]
                        (throw (ex-info "Test error"
                                        {:status 400
                                         :headers {"Content-Type" "text/html; charset=utf-8"}
                                         :body "<!DOCTYPE html><html></html>"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response "<!DOCTYPE html><html></html>"})
                 (async/<!! (pt/-put conn url {:params {:id 1}}))))))

      (testing "custom error-handler"
        (with-redefs [client/put
                      (fn [_url _req]
                        (throw (ex-info "Test error"
                                        {:status 400
                                         :headers {"Content-Type" "application/json; charset=utf-8"}
                                         :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  "{\"message\":\"Something bad happen\"}")
                 (async/<!! (pt/-put (assoc conn :error-handler (comp :body ex-data))
                                     url
                                     {:params {:id 1}})))))))

    (testing "Exception"
      (with-redefs [client/put
                    (fn [_url _req]
                      (throw (Exception. "Test error")))]
        (let [{:keys [status status-text response]}
              (:err (async/<!! (pt/-put conn url {:params {:id 1}})))]
          (is (= status -1))
          (is (= status-text "Test error"))
          (is (= (type response) Exception)))))))

(deftest -delete-test
  (testing "Positive"
    (with-redefs [client/delete (fn [_url req]
                                  {:body req})]
      (is (= (t/->KintoneResponse
              {:headers {"X-Cybozu-API-Token" "TestApiToken"}
               :accept :json
               :content-type :json
               :as :json
               :coerce :unexceptional
               :retry-handler no-retry
               :connection-timeout 10000
               :connection-request-timeout 30000
               :socket-timeout 30000
               :form-params {:id 1}}
              nil)
             (async/<!! (pt/-delete conn url {:params {:id 1}}))))))

  (testing "Positive but custom handler"
    (with-redefs [client/delete (fn [_url req]
                                  {:body req})]
      (is (= (t/->KintoneResponse
              {:id 1}
              nil)
             (async/<!! (pt/-delete (assoc conn :handler (comp :form-params :body))
                                    url
                                    {:params {:id 1}}))))))

  (testing "Negative"
    (testing "ExceptionInfo"
      (testing "JSON response"
        (with-redefs [client/delete
                      (fn [_url _req]
                        (throw (ex-info "Test error"
                                        {:status 400
                                         :headers {"Content-Type" "application/json; charset=utf-8"}
                                         :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response {:message "Something bad happen"}})
                 (async/<!! (pt/-delete conn url {:params {:id 1}}))))))

      (testing "HTML response"
        (with-redefs [client/delete
                      (fn [_url _req]
                        (throw (ex-info "Test error"
                                        {:status 400
                                         :headers {"Content-Type" "text/html; charset=utf-8"}
                                         :body "<!DOCTYPE html><html></html>"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response "<!DOCTYPE html><html></html>"})
                 (async/<!! (pt/-delete conn url {:params {:id 1}}))))))

      (testing "custom error-handler"
        (with-redefs [client/delete
                      (fn [_url _req]
                        (throw (ex-info "Test error"
                                        {:status 400
                                         :headers {"Content-Type" "application/json; charset=utf-8"}
                                         :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  "{\"message\":\"Something bad happen\"}")
                 (async/<!! (pt/-delete (assoc conn :error-handler (comp :body ex-data))
                                        url
                                        {:params {:id 1}})))))))

    (testing "Exception"
      (with-redefs [client/delete
                    (fn [_url _req]
                      (throw (Exception. "Test error")))]
        (let [{:keys [status status-text response]}
              (:err (async/<!! (pt/-delete conn url {:params {:id 1}})))]
          (is (= status -1))
          (is (= status-text "Test error"))
          (is (= (type response) Exception)))))))

(deftest -get-blob-test
  (testing "Positive"
    (with-redefs [client/post (fn [_url req]
                                {:body req})]
      (is (= (t/->KintoneResponse
              {:headers {"X-Cybozu-API-Token" "TestApiToken"
                         "X-HTTP-Method-Override" "GET"}
               :content-type :json
               :retry-handler no-retry
               :connection-timeout 10000
               :connection-request-timeout 30000
               :socket-timeout 30000
               :form-params {:id 1}
               :as :byte-array}
              nil)
             (async/<!! (pt/-get-blob conn url {:params {:id 1}}))))

      (is (= (t/->KintoneResponse
              {:headers {"X-Cybozu-API-Token" "TestApiToken"
                         "X-HTTP-Method-Override" "GET"}
               :content-type :json
               :retry-handler no-retry
               :connection-timeout 10000
               :connection-request-timeout 30000
               :socket-timeout 30000
               :form-params {:id 1}
               :as :auto}
              nil)
             (async/<!! (pt/-get-blob conn url {:params {:id 1}
                                                :as :auto}))))))

  (testing "Positive but custom handler"
    (with-redefs [client/post (fn [_url req]
                                {:body req})]
      (is (= (t/->KintoneResponse
              {:id 1}
              nil)
             (async/<!! (pt/-get-blob (assoc conn :handler (comp :form-params :body))
                                      url
                                      {:params {:id 1}}))))))

  (testing "Negative"
    (testing "ExceptionInfo"
      (testing "JSON response"
        (with-redefs [client/post
                      (fn [_url _req]
                        (throw (ex-info "Test error"
                                        {:status 400
                                         :headers {"Content-Type" "application/json; charset=utf-8"}
                                         :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response {:message "Something bad happen"}})
                 (async/<!! (pt/-get-blob conn url {:params {:id 1}}))))))

      (testing "HTML response"
        (with-redefs [client/post
                      (fn [_url _req]
                        (throw (ex-info "Test error"
                                        {:status 400
                                         :headers {"Content-Type" "text/html; charset=utf-8"}
                                         :body "<!DOCTYPE html><html></html>"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response "<!DOCTYPE html><html></html>"})
                 (async/<!! (pt/-get-blob conn url {:params {:id 1}}))))))

      (testing "custom error-handler"
        (with-redefs [client/post
                      (fn [_url _req]
                        (throw (ex-info "Test error"
                                        {:status 400
                                         :headers {"Content-Type" "application/json; charset=utf-8"}
                                         :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  "{\"message\":\"Something bad happen\"}")
                 (async/<!! (pt/-get-blob (assoc conn :error-handler (comp :body ex-data))
                                          url
                                          {:params {:id 1}})))))))

    (testing "Exception"
      (with-redefs [client/post
                    (fn [_url _req]
                      (throw (Exception. "Test error")))]
        (let [{:keys [status status-text response]}
              (:err (async/<!! (pt/-get-blob conn url {:params {:id 1}})))]
          (is (= status -1))
          (is (= status-text "Test error"))
          (is (= (type response) Exception)))))))

(deftest -multipart-test
  (testing "Positive"
    (with-redefs [client/post (fn [_url req]
                                {:body req})]
      (is (= (t/->KintoneResponse
              {:headers {"X-Cybozu-API-Token" "TestApiToken"}
               :accept :json
               :as :json
               :coerce :unexceptional
               :retry-handler no-retry
               :connection-timeout 10000
               :connection-request-timeout 30000
               :socket-timeout 30000
               :multipart [{:id 1}]
               :multipart-charset "UTF-8"
               :multipart-mode HttpMultipartMode/BROWSER_COMPATIBLE}
              nil)
             (async/<!! (pt/-multipart-post conn url {:multipart [{:id 1}]}))))))

  (testing "Positive but custom handler"
    (with-redefs [client/post (fn [_url req]
                                {:body req})]
      (is (= (t/->KintoneResponse
              [{:id 1}]
              nil)
             (async/<!! (pt/-multipart-post (assoc conn :handler (comp :multipart :body))
                                            url
                                            {:multipart [{:id 1}]}))))))

  (testing "Negative"
    (testing "ExceptionInfo"
      (testing "JSON response"
        (with-redefs [client/post
                      (fn [_url _req]
                        (throw
                         (ex-info "Test error"
                                  {:status 400
                                   :headers {"Content-Type" "application/json; charset=utf-8"}
                                   :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response {:message "Something bad happen"}})
                 (async/<!! (pt/-multipart-post conn url {:multipart [{:id 1}]}))))))

      (testing "HTML response"
        (with-redefs [client/post
                      (fn [_url _req]
                        (throw
                         (ex-info "Test error"
                                  {:status 400
                                   :headers {"Content-Type" "text/html; charset=utf-8"}
                                   :body "<!DOCTYPE html><html></html>"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response "<!DOCTYPE html><html></html>"})
                 (async/<!! (pt/-multipart-post conn url {:multipart [{:id 1}]}))))))

      (testing "custom error-handler"
        (with-redefs [client/post
                      (fn [_url _req]
                        (throw
                         (ex-info "Test error"
                                  {:status 400
                                   :headers {"Content-Type" "application/json; charset=utf-8"}
                                   :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  "{\"message\":\"Something bad happen\"}")
                 (async/<!! (pt/-multipart-post (assoc conn :error-handler (comp :body ex-data))
                                                url
                                                {:multipart [{:id 1}]})))))))

    (testing "Exception"
      (with-redefs [client/post
                    (fn [_url _req]
                      (throw (Exception. "Test error")))]
        (let [{:keys [status status-text response]}
              (:err (async/<!! (pt/-multipart-post conn url {:multipart [{:id 1}]})))]
          (is (= status -1))
          (is (= status-text "Test error"))
          (is (= (type response) Exception)))))))

(deftest connection-pool-test
  (with-redefs [client/post (fn [_url req]
                              {:body (:connection-manager req)})]
    (testing "The shared pool is used by default"
      (let [pool (:res (async/<!! (pt/-post (new-connection {:auth auth
                                                             :domain "sample.kintone.com"})
                                            url
                                            {})))]
        (is (conn-mgr/reusable? pool))
        (is (identical? pool
                        (:res (async/<!! (pt/-post (new-connection {:auth auth
                                                                    :domain "other.kintone.com"})
                                                   url
                                                   {})))))))

    (testing "The given pool is used"
      (let [pool (make-connection-pool)]
        (try
          (is (identical? pool
                          (:res (async/<!! (pt/-post (new-connection {:auth auth
                                                                      :domain "sample.kintone.com"
                                                                      :connection-pool pool})
                                                     url
                                                     {})))))
          (finally
            (close-connection-pool pool)))))

    (testing "No pool is used when it is false"
      (is (nil? (:res (async/<!! (pt/-post conn url {})))))))

  (testing "A value that is neither a pool nor false is rejected"
    (is (thrown? IllegalArgumentException
          (new-connection {:auth auth
                           :domain "sample.kintone.com"
                           :connection-pool true})))))

(deftest make-connection-pool-test
  (testing "The default limits suit kintone"
    (let [pool (make-connection-pool)]
      (try
        (is (conn-mgr/reusable? pool))
        (is (= 100 (.getDefaultMaxPerRoute pool)))
        (is (= 1000 (.getMaxTotal pool)))
        (finally
          (close-connection-pool pool)))))

  (testing "Options override the defaults"
    (let [pool (make-connection-pool {:default-per-route 5 :threads 20})]
      (try
        (is (= 5 (.getDefaultMaxPerRoute pool)))
        (is (= 20 (.getMaxTotal pool)))
        (finally
          (close-connection-pool pool))))))

(deftest close-connection-pool-test
  (let [pool (make-connection-pool)]
    (close-connection-pool pool)
    (testing "A closed pool gives no connection"
      (is (thrown? IllegalStateException
            (.get (.requestConnection pool (HttpRoute. (HttpHost. "sample.kintone.com" 443 "https")) nil)
                  1
                  TimeUnit/SECONDS))))

    (testing "Closing it again is harmless"
      (is (nil? (close-connection-pool pool))))))

(deftest connection-timeout-test
  (with-redefs [client/post (fn [_url req]
                              {:body (select-keys req [:connection-timeout :connection-request-timeout])})]
    (testing "Waiting for a connection from the pool is limited by default"
      (is (= {:connection-timeout 10000 :connection-request-timeout 30000}
             (:res (async/<!! (pt/-post conn url {}))))))

    (testing "Each timeout is set by its own option"
      (is (= {:connection-timeout 500 :connection-request-timeout 30000}
             (:res (async/<!! (pt/-post (assoc conn :connection-timeout 500) url {})))))
      (is (= {:connection-timeout 10000 :connection-request-timeout 500}
             (:res (async/<!! (pt/-post (assoc conn :connection-request-timeout 500) url {}))))))))

(deftest channel-test
  (with-redefs [client/post (fn [_url req]
                              {:body req})]
    (let [c (pt/-post conn url {})]
      (is (some? (async/<!! c)))
      (is (nil? (async/<!! c))
          "The channel is closed after the response"))))

(deftest -get-blob-json-error-test
  (with-redefs [client/post
                (fn [_url _req]
                  (throw (ex-info "Test error"
                                  {:status 404
                                   :headers {"Content-Type" "application/json; charset=utf-8"}
                                   :body (.getBytes "{\"message\":\"Not found\"}" "UTF-8")})))]
    (is (= (t/->KintoneResponse
            nil
            {:status 404
             :status-text "404"
             :response {:message "Not found"}})
           (async/<!! (pt/-get-blob conn url {:params {:fileKey "x"}}))))))

(deftest -get-blob-stream-test
  (with-redefs [client/post (fn [_url req]
                              {:body (.getBytes "abc") :as (:as req)})]
    (let [res (:res (async/<!! (pt/-get-blob (assoc conn :handler identity) url {:as :stream})))]
      (is (= :byte-array (:as res))
          "The body is read completely before the stream is returned")
      (is (= "abc" (slurp (:body res)))))))

(deftest -get-blob-reader-test
  (testing "The body is read completely before the reader is returned"
    (with-redefs [client/post (fn [_url req]
                                {:body (.getBytes "あいう" "Shift_JIS")
                                 :headers {"content-type" "text/plain; charset=Shift_JIS"}
                                 :as (:as req)})]
      (let [res (:res (async/<!! (pt/-get-blob (assoc conn :handler identity) url {:as :reader})))]
        (is (= :byte-array (:as res)))
        (is (instance? java.io.Reader (:body res)))
        (is (= "あいう" (slurp (:body res)))))))

  (testing "A JSON error response is parsed"
    (with-redefs [client/post (fn [_url req]
                                (is (= :byte-array (:as req)))
                                (throw (ex-info "error"
                                                {:status 404
                                                 :reason-phrase "Not Found"
                                                 :headers {"Content-Type" "application/json"}
                                                 :body (.getBytes "{\"code\":\"GAIA_BL01\"}")})))]
      (is (= {:code "GAIA_BL01"}
             (:response (:err (async/<!! (pt/-get-blob conn url {:as :reader})))))))))

(defn- with-server
  "Starts a local HTTP server that sends the responses in order, and calls f with
  a connection that has a pool of its own, the URL, and a function that returns
  the number of connections of the pool in use.
  :length is the Content-Length when it differs from the size of the body."
  [responses f]
  (let [rest-responses (atom responses)
        server (HttpServer/create (InetSocketAddress. (InetAddress/getLoopbackAddress) 0) 0)
        pool (make-connection-pool)]
    (.createContext server "/"
                    (reify HttpHandler
                      (handle [_ exchange]
                        (let [[{:keys [status content-type ^bytes body length]}] @rest-responses]
                          (swap! rest-responses rest)
                          (with-open [exchange exchange]
                            (.add (.getResponseHeaders exchange) "Content-Type" content-type)
                            (.sendResponseHeaders exchange status (or length (alength body)))
                            (.write (.getResponseBody exchange) body)
                            (.flush (.getResponseBody exchange)))))))
    (.start server)
    (try
      (f (assoc conn :connection-pool pool)
         (str "http://localhost:" (.getPort (.getAddress server)) "/k/v1/file.json")
         #(.getLeased (.getTotalStats pool)))
      (finally
        (close-connection-pool pool)
        (.stop server 0)))))

(def ^:private file-response
  {:status 200 :content-type "application/octet-stream" :body (.getBytes "abc")})

(defn- error-response [status]
  {:status status
   :content-type "application/json; charset=utf-8"
   :body (.getBytes "{\"code\":\"GAIA_BL01\"}")})

(deftest -get-blob-lazy-stream-test
  (testing "The stream holds a connection until it is closed"
    (with-server [file-response]
      (fn [conn url leased]
        (let [res (async/<!! (pt/-get-blob conn url {:as :lazy-stream}))]
          (is (nil? (:err res)))
          (is (= 1 (leased)))
          (with-open [^InputStream body (:res res)]
            (is (= (int \a) (.read body)))
            (is (= 1 (leased))))
          (is (= 0 (leased)))))))

  (testing "The stream gives the whole body"
    (with-server [file-response]
      (fn [conn url _leased]
        (with-open [^InputStream body (:res (async/<!! (pt/-get-blob conn url {:as :lazy-stream})))]
          (is (= "abc" (slurp body)))))))

  (testing "An error response is parsed and holds no connection"
    (with-server [(error-response 404)]
      (fn [conn url leased]
        (is (= (t/->KintoneResponse nil {:status 404
                                         :status-text "404"
                                         :response {:code "GAIA_BL01"}})
               (async/<!! (pt/-get-blob conn url {:as :lazy-stream}))))
        (is (= 0 (leased))))))

  (testing "An error-handler receives the body as bytes, as with the other values of :as"
    (with-server [(error-response 404)]
      (fn [conn url _leased]
        (is (= "{\"code\":\"GAIA_BL01\"}"
               (-> (assoc conn :error-handler ex-data)
                   (pt/-get-blob url {:as :lazy-stream})
                   async/<!!
                   :err
                   :body
                   (String.)))))))

  (testing "A request sent again holds only the connection of the last response"
    (with-redefs [kintone-client.connection/sleep (constantly nil)]
      (with-server [(error-response 503) (error-response 502) file-response]
        (fn [conn url leased]
          (with-open [^InputStream body (:res (async/<!! (pt/-get-blob (assoc conn :retry-count 2)
                                                                       url
                                                                       {:as :lazy-stream})))]
            (is (= 1 (leased)))
            (is (= "abc" (slurp body))))
          (is (= 0 (leased)))))))

  (testing "The stream is closed when the handler throws an exception"
    (with-server [file-response]
      (fn [conn url leased]
        (is (= "Handler error"
               (-> (assoc conn :handler (fn [_] (throw (Exception. "Handler error"))))
                   (pt/-get-blob url {:as :lazy-stream})
                   async/<!!
                   :err
                   :status-text)))
        (is (= 0 (leased))))))

  (testing "A connection lost while reading throws an exception to the reader"
    (with-server [(assoc file-response :length 100)]
      (fn [conn url leased]
        (let [{:keys [res err]} (async/<!! (pt/-get-blob conn url {:as :lazy-stream}))]
          (is (nil? err))
          (is (thrown? IOException
                (slurp res)))
          (is (= 0 (leased)))))))

  (testing "It works without a pool"
    (with-server [file-response]
      (fn [conn url _leased]
        (with-open [^InputStream body (:res (async/<!! (pt/-get-blob (assoc conn :connection-pool false)
                                                                     url
                                                                     {:as :lazy-stream})))]
          (is (= "abc" (slurp body))))))))

(defn- failing
  "Returns a mock of a clj-http function that fails with the statuses in order
  and then succeeds, and an atom that counts its calls."
  [statuses]
  (let [calls (atom 0)]
    [(fn [_url _req]
       (let [status (nth statuses @calls nil)]
         (swap! calls inc)
         (if status
           (throw (ex-info "error" {:status status}))
           {:body "ok"})))
     calls]))

(deftest retry-test
  (let [conn (assoc conn :retry-count 2)
        sleeps (atom [])]
    (with-redefs [kintone-client.connection/sleep #(swap! sleeps conj %)]
      (testing "A request is sent again on 429 and 503, and the success is returned"
        (let [[f calls] (failing [429 503])]
          (with-redefs [client/post f]
            (reset! sleeps [])
            (is (= (t/->KintoneResponse "ok" nil)
                   (async/<!! (pt/-post conn url {}))))
            (is (= 3 @calls))
            (is (= [1000 2000] @sleeps)))))

      (testing "The last error is returned when the count is used up"
        (let [[f calls] (failing [503 503 503 503])]
          (with-redefs [client/put f]
            (is (= {:status 503 :status-text "503" :response nil}
                   (:err (async/<!! (pt/-put conn url {})))))
            (is (= 3 @calls)))))

      (testing "The handlers are called once, with the last result"
        (let [[f _] (failing [503])
              handled (atom 0)]
          (with-redefs [client/post f]
            (async/<!! (pt/-post (assoc conn
                                        :handler #(do (swap! handled inc) %)
                                        :error-handler #(do (swap! handled inc) %))
                                 url
                                 {}))
            (is (= 1 @handled)))))

      (testing "A request that reads is sent again on 502 and 504"
        (let [[f calls] (failing [502 504])]
          (with-redefs [client/post f]
            (is (nil? (:err (async/<!! (pt/-get conn url {})))))
            (is (= 3 @calls))))
        (let [[f calls] (failing [502 504])]
          (with-redefs [client/get f]
            (is (nil? (:err (async/<!! (pt/-get conn user-api-url {})))))
            (is (= 3 @calls))))
        (let [[f calls] (failing [502 504])]
          (with-redefs [client/post f]
            (is (nil? (:err (async/<!! (pt/-get-blob conn url {})))))
            (is (= 3 @calls)))))

      (testing "Getting records by a cursor is not sent again on 502 and 504, but is on 429 and 503"
        (let [cursor-url (pt/-url conn "/v1/records/cursor.json")]
          (doseq [status [502 504]]
            (let [[f calls] (failing [status])]
              (with-redefs [client/post f]
                (is (= status (:status (:err (async/<!! (pt/-get conn cursor-url {})))))))
              (is (= 1 @calls))))
          (let [[f calls] (failing [429 503])]
            (with-redefs [client/post f]
              (is (nil? (:err (async/<!! (pt/-get conn cursor-url {}))))))
            (is (= 3 @calls)))))

      (testing "A request that writes is not sent again on 502 and 504"
        (doseq [status [502 504]
                [redef send] [[#'client/post pt/-post]
                              [#'client/put pt/-put]
                              [#'client/delete pt/-delete]
                              [#'client/post pt/-multipart-post]]]
          (let [[f calls] (failing [status])]
            (with-redefs-fn {redef f}
              #(is (= status (:status (:err (async/<!! (send conn url {})))))))
            (is (= 1 @calls)))))

      (testing "Other statuses are not sent again"
        (doseq [status [400 401 403 404 500 520]]
          (let [[f calls] (failing [status])]
            (with-redefs [client/post f]
              (is (= status (:status (:err (async/<!! (pt/-get conn url {})))))))
            (is (= 1 @calls)))))

      (testing "A failure without a status is not sent again"
        (let [calls (atom 0)]
          (with-redefs [client/post (fn [_url _req]
                                      (swap! calls inc)
                                      (throw (java.net.SocketTimeoutException. "Read timed out")))]
            (is (= -1 (:status (:err (async/<!! (pt/-get conn url {}))))))
            (is (= 1 @calls)))))

      (testing "A file upload from a stream is not sent again"
        (let [[f calls] (failing [503])]
          (with-redefs [client/post f]
            (is (= 503 (:status (:err (async/<!! (pt/-multipart-post
                                                  conn
                                                  url
                                                  {:multipart [{:name "file"
                                                                :content (java.io.ByteArrayInputStream.
                                                                          (.getBytes "abc"))}]}))))))
            (is (= 1 @calls)))))

      (testing "A file upload that is not from a stream is sent again"
        (let [[f calls] (failing [503])]
          (with-redefs [client/post f]
            (is (nil? (:err (async/<!! (pt/-multipart-post
                                        conn
                                        url
                                        {:multipart [{:name "file" :content "abc"}]})))))
            (is (= 2 @calls)))))

      (testing "Nothing is sent again by default"
        (let [[f calls] (failing [503])]
          (with-redefs [client/post f]
            (is (= 503 (:status (:err (async/<!! (pt/-post (assoc conn :retry-count nil) url {}))))))
            (is (= 1 @calls))))))))

(deftest retry-interval-test
  (is (= [1000 2000 4000 8000 10000 10000 10000]
         (map @#'kintone-client.connection/retry-interval-ms [0 1 2 3 4 5 100]))))

(deftest invalid-retry-count-test
  (doseq [retry-count [-1 1.5 "1"]]
    (is (thrown? IllegalArgumentException
          (new-connection {:auth auth
                           :domain "sample.kintone.com"
                           :retry-count retry-count})))))
