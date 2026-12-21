(ns kintone-client.connection-test
  (:require
   [clj-http.client :as client]
   [clojure.core.async :refer [<!!]]
   [clojure.test :refer [deftest is testing]]
   [kintone-client.authentication :as auth]
   [kintone-client.connection :refer [new-connection]]
   [kintone-client.protocols :as pt]
   [kintone-client.types :as t])
  (:import
   (org.apache.http.entity.mime
    HttpMultipartMode)))

(def ^:private auth
  (auth/new-auth {:api-token "TestApiToken"}))

(deftest new-connection-test
  (is (= {:auth auth
          :domain "sample.kintone.com"
          :guest-space-id nil
          :handler nil
          :error-handler nil
          :connection-timeout nil
          :socket-timeout nil
          :headers nil}
         (into {} (new-connection {:auth auth
                                   :domain "sample.kintone.com"}))))

  (is (= {:auth auth
          :domain "sample.kintone.com"
          :guest-space-id nil
          :handler println
          :error-handler prn
          :connection-timeout nil
          :socket-timeout nil
          :headers nil}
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
  (new-connection {:auth auth
                   :domain "sample.kintone.com"}))

(def ^:private url
  (pt/-url conn "/mypath"))

(def ^:private user-api-url
  (pt/-user-api-url conn "/mypath"))

(deftest -get-test
  (testing "Positive"
    (testing "default-handler"
      (with-redefs [client/post (fn [_url req h _eh]
                                  (h {:body req}))]
        (is (= (t/->KintoneResponse
                {:headers {"X-Cybozu-API-Token" "TestApiToken"
                           "X-HTTP-Method-Override" "GET"}
                 :accept :json
                 :content-type :json
                 :as :json
                 :async? true
                 :coerce :unexceptional
                 :connection-timeout 10000
                 :socket-timeout 30000
                 :form-params {:id 1}}
                nil)
               (<!! (pt/-get conn url {:params {:id 1}}))))))

    (testing "default-handler-user-api"
      (with-redefs [client/get (fn [_url req h _eh]
                                 (h {:body req}))]
        (is (= (t/->KintoneResponse
                {:headers {"X-Cybozu-API-Token" "TestApiToken"}
                 :accept :json
                 :as :json
                 :async? true
                 :coerce :unexceptional
                 :connection-timeout 10000
                 :socket-timeout 30000
                 :query-params {:id 1}}
                nil)
               (<!! (pt/-get conn user-api-url {:params {:id 1}}))))))

    (testing "custom handler"
      (with-redefs [client/post (fn [_url req h _eh]
                                  (h {:body req}))]
        (is (= (t/->KintoneResponse
                {:body {:headers {"X-Cybozu-API-Token" "TestApiToken"
                                  "X-HTTP-Method-Override" "GET"}
                        :accept :json
                        :content-type :json
                        :as :json
                        :async? true
                        :coerce :unexceptional
                        :connection-timeout 10000
                        :socket-timeout 30000
                        :form-params {:id 1}}}
                nil)
               (<!! (pt/-get (assoc conn :handler identity)
                             url
                             {:params {:id 1}}))))))

    (testing "custom handler user api"
      (with-redefs [client/get (fn [_url req h _eh]
                                 (h {:body req}))]
        (is (= (t/->KintoneResponse
                {:body {:headers {"X-Cybozu-API-Token" "TestApiToken"}
                        :accept :json
                        :as :json
                        :async? true
                        :coerce :unexceptional
                        :connection-timeout 10000
                        :socket-timeout 30000
                        :query-params {:id 1}}}
                nil)
               (<!! (pt/-get (assoc conn :handler identity)
                             user-api-url
                             {:params {:id 1}})))))))

  (testing "Negative"
    (testing "ExceptionInfo"
      (testing "JSON response"
        (with-redefs [client/post
                      (fn [_url _req _h eh]
                        (eh (ex-info "Test error"
                                     {:status 400
                                      :headers {"Content-Type" "application/json; charset=utf-8"}
                                      :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response {:message "Something bad happen"}})
                 (<!! (pt/-get conn url {:params {:id 1}}))))))

      (testing "JSON response user api"
        (with-redefs [client/get
                      (fn [_url _req _h eh]
                        (eh (ex-info "Test error"
                                     {:status 400
                                      :headers {"Content-Type" "application/json; charset=utf-8"}
                                      :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response {:message "Something bad happen"}})
                 (<!! (pt/-get conn user-api-url {:params {:id 1}}))))))

      (testing "HTML response"
        (with-redefs [client/post
                      (fn [_url _req _h eh]
                        (eh (ex-info "Test error"
                                     {:status 400
                                      :headers {"Content-Type" "text/html; charset=utf-8"}
                                      :body "<!DOCTYPE html><html></html>"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response "<!DOCTYPE html><html></html>"})
                 (<!! (pt/-get conn url {:params {:id 1}}))))))

      (testing "HTML response user api"
        (with-redefs [client/get
                      (fn [_url _req _h eh]
                        (eh (ex-info "Test error"
                                     {:status 400
                                      :headers {"Content-Type" "text/html; charset=utf-8"}
                                      :body "<!DOCTYPE html><html></html>"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response "<!DOCTYPE html><html></html>"})
                 (<!! (pt/-get conn user-api-url {:params {:id 1}}))))))

      (testing "custom error-handler"
        (with-redefs [client/post
                      (fn [_url _req _h eh]
                        (eh (ex-info "Test error"
                                     {:status 400
                                      :headers {"Content-Type" "application/json; charset=utf-8"}
                                      :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  "{\"message\":\"Something bad happen\"}")
                 (<!! (pt/-get (assoc conn :error-handler (fn [err] (:body (ex-data err))))
                               url
                               {:params {:id 1}}))))))

      (testing "custom error-handler user api"
        (with-redefs [client/get
                      (fn [_url _req _h eh]
                        (eh (ex-info "Test error"
                                     {:status 400
                                      :headers {"Content-Type" "application/json; charset=utf-8"}
                                      :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  "{\"message\":\"Something bad happen\"}")
                 (<!! (pt/-get (assoc conn :error-handler (fn [err] (:body (ex-data err))))
                               user-api-url
                               {:params {:id 1}})))))))

    (testing "Exception"
      (with-redefs [client/post
                    (fn [_url _req _h eh]
                      (eh (Exception. "Test error")))]
        (let [{:keys [status status-text response]}
              (:err (<!! (pt/-get conn url {:params {:id 1}})))]
          (is (= status -1))
          (is (= status-text "Test error"))
          (is (= (type response) Exception)))))

    (testing "Exception user api"
      (with-redefs [client/get
                    (fn [_url _req _h eh]
                      (eh (Exception. "Test error")))]
        (let [{:keys [status status-text response]}
              (:err (<!! (pt/-get conn user-api-url {:params {:id 1}})))]
          (is (= status -1))
          (is (= status-text "Test error"))
          (is (= (type response) Exception)))))))

(deftest -post-test
  (testing "Positive"
    (with-redefs [client/post (fn [_url req h _eh]
                                (h {:body req}))]
      (is (= (t/->KintoneResponse
              {:headers {"X-Cybozu-API-Token" "TestApiToken"}
               :accept :json
               :content-type :json
               :as :json
               :async? true
               :coerce :unexceptional
               :connection-timeout 10000
               :socket-timeout 30000
               :form-params {:id 1}}
              nil)
             (<!! (pt/-post conn url {:params {:id 1}}))))))

  (testing "Positive but custom handler"
    (with-redefs [client/post (fn [_url req h _eh]
                                (h {:body req}))]
      (is (= (t/->KintoneResponse
              {:id 1}
              nil)
             (<!! (pt/-post (assoc conn :handler (comp :form-params :body))
                            url
                            {:params {:id 1}}))))))

  (testing "Negative"
    (testing "ExceptionInfo"
      (testing "JSON response"
        (with-redefs [client/post
                      (fn [_url _req _h eh]
                        (eh (ex-info "Test error"
                                     {:status 400
                                      :headers {"Content-Type" "application/json; charset=utf-8"}
                                      :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response {:message "Something bad happen"}})
                 (<!! (pt/-post conn url {:params {:id 1}}))))))

      (testing "HTML response"
        (with-redefs [client/post
                      (fn [_url _req _h eh]
                        (eh (ex-info "Test error"
                                     {:status 400
                                      :headers {"Content-Type" "text/html; charset=utf-8"}
                                      :body "<!DOCTYPE html><html></html>"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response "<!DOCTYPE html><html></html>"})
                 (<!! (pt/-post conn url {:params {:id 1}}))))))

      (testing "custom error-handler"
        (with-redefs [client/post
                      (fn [_url _req _h eh]
                        (eh (ex-info "Test error"
                                     {:status 400
                                      :headers {"Content-Type" "text/html; charset=utf-8"}
                                      :body "<!DOCTYPE html><html></html>"})))]
          (is (= (t/->KintoneResponse
                  nil
                  "<!DOCTYPE html><html></html>")
                 (<!! (pt/-post (assoc conn :error-handler (fn [err] (:body (ex-data err))))
                                url
                                {:params {:id 1}})))))))

    (testing "Exception"
      (with-redefs [client/post
                    (fn [_url _req _h eh]
                      (eh (Exception. "Test error")))]
        (let [{:keys [status status-text response]}
              (:err (<!! (pt/-post conn url {:params {:id 1}})))]
          (is (= status -1))
          (is (= status-text "Test error"))
          (is (= (type response) Exception)))))))

(deftest -put-test
  (testing "Positive"
    (with-redefs [client/put (fn [_url req h _eh]
                               (h {:body req}))]
      (is (= (t/->KintoneResponse
              {:headers {"X-Cybozu-API-Token" "TestApiToken"}
               :accept :json
               :content-type :json
               :as :json
               :async? true
               :coerce :unexceptional
               :connection-timeout 10000
               :socket-timeout 30000
               :form-params {:id 1}}
              nil)
             (<!! (pt/-put conn url {:params {:id 1}}))))))

  (testing "Positive but custom handler"
    (with-redefs [client/put (fn [_url req h _eh]
                               (h {:body req}))]
      (is (= (t/->KintoneResponse
              {:id 1}
              nil)
             (<!! (pt/-put (assoc conn :handler (comp :form-params :body))
                           url
                           {:params {:id 1}}))))))

  (testing "Negative"
    (testing "ExceptionInfo"
      (testing "JSON response"
        (with-redefs [client/put
                      (fn [_url _req _h eh]
                        (eh (ex-info "Test error"
                                     {:status 400
                                      :headers {"Content-Type" "application/json; charset=utf-8"}
                                      :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response {:message "Something bad happen"}})
                 (<!! (pt/-put conn url {:params {:id 1}}))))))

      (testing "HTML response"
        (with-redefs [client/put
                      (fn [_url _req _h eh]
                        (eh (ex-info "Test error"
                                     {:status 400
                                      :headers {"Content-Type" "text/html; charset=utf-8"}
                                      :body "<!DOCTYPE html><html></html>"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response "<!DOCTYPE html><html></html>"})
                 (<!! (pt/-put conn url {:params {:id 1}}))))))

      (testing "custom error-handler"
        (with-redefs [client/put
                      (fn [_url _req _h eh]
                        (eh (ex-info "Test error"
                                     {:status 400
                                      :headers {"Content-Type" "application/json; charset=utf-8"}
                                      :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  "{\"message\":\"Something bad happen\"}")
                 (<!! (pt/-put (assoc conn :error-handler (comp :body ex-data))
                               url
                               {:params {:id 1}})))))))

    (testing "Exception"
      (with-redefs [client/put
                    (fn [_url _req _h eh]
                      (eh (Exception. "Test error")))]
        (let [{:keys [status status-text response]}
              (:err (<!! (pt/-put conn url {:params {:id 1}})))]
          (is (= status -1))
          (is (= status-text "Test error"))
          (is (= (type response) Exception)))))))

(deftest -delete-test
  (testing "Positive"
    (with-redefs [client/delete (fn [_url req h _eh]
                                  (h {:body req}))]
      (is (= (t/->KintoneResponse
              {:headers {"X-Cybozu-API-Token" "TestApiToken"}
               :accept :json
               :content-type :json
               :as :json
               :async? true
               :coerce :unexceptional
               :connection-timeout 10000
               :socket-timeout 30000
               :form-params {:id 1}}
              nil)
             (<!! (pt/-delete conn url {:params {:id 1}}))))))

  (testing "Positive but custom handler"
    (with-redefs [client/delete (fn [_url req h _eh]
                                  (h {:body req}))]
      (is (= (t/->KintoneResponse
              {:id 1}
              nil)
             (<!! (pt/-delete (assoc conn :handler (comp :form-params :body))
                              url
                              {:params {:id 1}}))))))

  (testing "Negative"
    (testing "ExceptionInfo"
      (testing "JSON response"
        (with-redefs [client/delete
                      (fn [_url _req _h eh]
                        (eh (ex-info "Test error"
                                     {:status 400
                                      :headers {"Content-Type" "application/json; charset=utf-8"}
                                      :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response {:message "Something bad happen"}})
                 (<!! (pt/-delete conn url {:params {:id 1}}))))))

      (testing "HTML response"
        (with-redefs [client/delete
                      (fn [_url _req _h eh]
                        (eh (ex-info "Test error"
                                     {:status 400
                                      :headers {"Content-Type" "text/html; charset=utf-8"}
                                      :body "<!DOCTYPE html><html></html>"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response "<!DOCTYPE html><html></html>"})
                 (<!! (pt/-delete conn url {:params {:id 1}}))))))

      (testing "custom error-handler"
        (with-redefs [client/delete
                      (fn [_url _req _h eh]
                        (eh (ex-info "Test error"
                                     {:status 400
                                      :headers {"Content-Type" "application/json; charset=utf-8"}
                                      :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  "{\"message\":\"Something bad happen\"}")
                 (<!! (pt/-delete (assoc conn :error-handler (comp :body ex-data))
                                  url
                                  {:params {:id 1}})))))))

    (testing "Exception"
      (with-redefs [client/delete
                    (fn [_url _req _h eh]
                      (eh (Exception. "Test error")))]
        (let [{:keys [status status-text response]}
              (:err (<!! (pt/-delete conn url {:params {:id 1}})))]
          (is (= status -1))
          (is (= status-text "Test error"))
          (is (= (type response) Exception)))))))

(deftest -get-blob-test
  (testing "Positive"
    (with-redefs [client/post (fn [_url req h _eh]
                                (h {:body req}))]
      (is (= (t/->KintoneResponse
              {:headers {"X-Cybozu-API-Token" "TestApiToken"
                         "X-HTTP-Method-Override" "GET"}
               :content-type :json
               :async? true
               :connection-timeout 10000
               :socket-timeout 30000
               :form-params {:id 1}
               :as :byte-array}
              nil)
             (<!! (pt/-get-blob conn url {:params {:id 1}}))))

      (is (= (t/->KintoneResponse
              {:headers {"X-Cybozu-API-Token" "TestApiToken"
                         "X-HTTP-Method-Override" "GET"}
               :content-type :json
               :async? true
               :connection-timeout 10000
               :socket-timeout 30000
               :form-params {:id 1}
               :as :stream}
              nil)
             (<!! (pt/-get-blob conn url {:params {:id 1}
                                          :as :stream}))))))

  (testing "Positive but custom handler"
    (with-redefs [client/post (fn [_url req h _eh]
                                (h {:body req}))]
      (is (= (t/->KintoneResponse
              {:id 1}
              nil)
             (<!! (pt/-get-blob (assoc conn :handler (comp :form-params :body))
                                url
                                {:params {:id 1}}))))))

  (testing "Negative"
    (testing "ExceptionInfo"
      (testing "JSON response"
        (with-redefs [client/post
                      (fn [_url _req _h eh]
                        (eh (ex-info "Test error"
                                     {:status 400
                                      :headers {"Content-Type" "application/json; charset=utf-8"}
                                      :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response {:message "Something bad happen"}})
                 (<!! (pt/-get-blob conn url {:params {:id 1}}))))))

      (testing "HTML response"
        (with-redefs [client/post
                      (fn [_url _req _h eh]
                        (eh (ex-info "Test error"
                                     {:status 400
                                      :headers {"Content-Type" "text/html; charset=utf-8"}
                                      :body "<!DOCTYPE html><html></html>"})))]
          (is (= (t/->KintoneResponse
                  nil
                  {:status 400
                   :status-text "400"
                   :response "<!DOCTYPE html><html></html>"})
                 (<!! (pt/-get-blob conn url {:params {:id 1}}))))))

      (testing "custom error-handler"
        (with-redefs [client/post
                      (fn [_url _req _h eh]
                        (eh (ex-info "Test error"
                                     {:status 400
                                      :headers {"Content-Type" "application/json; charset=utf-8"}
                                      :body "{\"message\":\"Something bad happen\"}"})))]
          (is (= (t/->KintoneResponse
                  nil
                  "{\"message\":\"Something bad happen\"}")
                 (<!! (pt/-get-blob (assoc conn :error-handler (comp :body ex-data))
                                    url
                                    {:params {:id 1}})))))))

    (testing "Exception"
      (with-redefs [client/post
                    (fn [_url _req _h eh]
                      (eh (Exception. "Test error")))]
        (let [{:keys [status status-text response]}
              (:err (<!! (pt/-get-blob conn url {:params {:id 1}})))]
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
               :connection-timeout 10000
               :socket-timeout 30000
               :multipart [{:id 1}]
               :multipart-charset "UTF-8"
               :multipart-mode HttpMultipartMode/BROWSER_COMPATIBLE}
              nil)
             (<!! (pt/-multipart-post conn url {:multipart [{:id 1}]}))))))

  (testing "Positive but custom handler"
    (with-redefs [client/post (fn [_url req]
                                {:body req})]
      (is (= (t/->KintoneResponse
              [{:id 1}]
              nil)
             (<!! (pt/-multipart-post (assoc conn :handler (comp :multipart :body))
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
                 (<!! (pt/-multipart-post conn url {:multipart [{:id 1}]}))))))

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
                 (<!! (pt/-multipart-post conn url {:multipart [{:id 1}]}))))))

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
                 (<!! (pt/-multipart-post (assoc conn :error-handler (comp :body ex-data))
                                          url
                                          {:multipart [{:id 1}]})))))))

    (testing "Exception"
      (with-redefs [client/post
                    (fn [_url _req]
                      (throw (Exception. "Test error")))]
        (let [{:keys [status status-text response]}
              (:err (<!! (pt/-multipart-post conn url {:multipart [{:id 1}]})))]
          (is (= status -1))
          (is (= status-text "Test error"))
          (is (= (type response) Exception)))))))
