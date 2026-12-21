(ns kintone-client.authentication-test
  (:require
   [clojure.test :refer [deftest is]]
   [kintone-client.authentication :refer [new-auth]]
   [kintone-client.protocols :as pt]))

(deftest new-auth-test
  (is (= {} (pt/-header (new-auth nil))))

  (is (= {"X-Cybozu-API-Token" "XXXYYYXXX"}
         (pt/-header (new-auth {:api-token "XXXYYYXXX"}))))

  (is (= {"Authorization" "Basic Zm9vZm9vOmJhcmJhcg=="
          "X-Cybozu-Authorization" "Zm9vZm9vOmJhcmJhcg=="}
         (pt/-header (new-auth {:basic {:username "foofoo"
                                        :password "barbar"}
                                :password {:username "foofoo"
                                           :password "barbar"}}))))

  (is (= {"Authorization" "Basic Zm9vZm9vOmJhcmJhcg=="
          "X-Cybozu-Authorization" "Zm9vZm9vOmJhcmJhcg=="
          "X-Cybozu-API-Token" "XXXYYYXXX"}
         (pt/-header (new-auth {:basic {:username "foofoo"
                                        :password "barbar"}
                                :password {:username "foofoo"
                                           :password "barbar"}
                                :api-token "XXXYYYXXX"}))))

  (is (= {"Authorization" "Bearer XXXYYYXXX"}
         (pt/-header (new-auth {:user-api-token "XXXYYYXXX"}))))

  (is (thrown? AssertionError
        (new-auth {:basic {:username "foofoo" :password "barbar"}
                   :user-api-token "XXXYYYXXX"}))))
