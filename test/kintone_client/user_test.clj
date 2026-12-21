(ns kintone-client.user-test
  (:require
   [clojure.core.async :as async]
   [clojure.test :refer [deftest is testing]]
   [kintone-client.test-helper :as h]
   [kintone-client.types :as t]
   [kintone-client.user :as user]))

(deftest get-users-test
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/users.json"
                               :req {:params {}}}
                              nil)
         (async/<!! (user/get-users h/fake-conn {}))))
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/users.json"
                               :req {:params {:ids [1 2 3]
                                              :offset 2
                                              :size 10}}}
                              nil)
         (async/<!! (user/get-users h/fake-conn {:ids [1 2 3]
                                                 :offset 2
                                                 :size 10}))))
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/users.json"
                               :req {:params {:codes ["a" "b"]
                                              :offset 2
                                              :size 10}}}
                              nil)
         (async/<!! (user/get-users h/fake-conn {:codes ["a" "b"]
                                                 :offset 2
                                                 :size 10})))))

(deftest add-users-test
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/users.json"
                               :req {:params {:users [{:code "user1"
                                                       :name "first"
                                                       :password "PASSWORD"}
                                                      {:code "user2"
                                                       :name "second"
                                                       :password "SECRET"
                                                       :valid false
                                                       :description ""}]}}}
                              nil)
         (async/<!! (user/add-users h/fake-conn [{:code "user1"
                                                  :name "first"
                                                  :password "PASSWORD"}
                                                 {:code "user2"
                                                  :name "second"
                                                  :password "SECRET"
                                                  :valid false
                                                  :description ""}])))))

(deftest update-user-test
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/users.json"
                               :req {:params {:users [{:code "user1"
                                                       :password "PASSWORD"}
                                                      {:code "user2"
                                                       :name "second"
                                                       :valid false
                                                       :description ""}]}}}
                              nil)
         (async/<!! (user/update-users h/fake-conn [{:code "user1"
                                                     :password "PASSWORD"}
                                                    {:code "user2"
                                                     :name "second"
                                                     :valid false
                                                     :description ""}])))))

(deftest delete-users
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/users.json"
                               :req {:params {:codes ["user1" "code"]}}}
                              nil)
         (async/<!! (user/delete-users h/fake-conn ["user1" "code"])))))

(deftest update-user-codes
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/users/codes.json"
                               :req {:params {:codes [{:currentCode "old"
                                                       :newCode "new"}
                                                      {:currentCode "code1"
                                                       :newCode "code2"}]}}}
                              nil)
         (async/<!! (user/update-user-codes h/fake-conn [{:currentCode "old"
                                                          :newCode "new"}
                                                         {:currentCode "code1"
                                                          :newCode "code2"}])))))

(deftest get-organizations
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/organizations.json"
                               :req {:params {}}}
                              nil)
         (async/<!! (user/get-organizations h/fake-conn {}))))
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/organizations.json"
                               :req {:params {:ids [1 10 20]
                                              :offset 2
                                              :size 5}}}
                              nil)
         (async/<!! (user/get-organizations h/fake-conn {:ids [1 10 20]
                                                         :offset 2
                                                         :size 5}))))
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/organizations.json"
                               :req {:params {:codes ["code1" "foo"]
                                              :offset 2
                                              :size 5}}}
                              nil)
         (async/<!! (user/get-organizations h/fake-conn {:codes ["code1" "foo"]
                                                         :offset 2
                                                         :size 5})))))

(deftest add-organizations
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/organizations.json"
                               :req {:params {:organizations [{:code "org1"
                                                               :name "ORG-A"}
                                                              {:code "new"
                                                               :name "new-organization"
                                                               :parentCode "org1"
                                                               :description ""}
                                                              {:code "ABC"
                                                               :name "abc"}]}}}
                              nil)
         (async/<!! (user/add-organizations h/fake-conn [{:code "org1"
                                                          :name "ORG-A"}
                                                         {:code "new"
                                                          :name "new-organization"
                                                          :parentCode "org1"
                                                          :description ""}
                                                         {:code "ABC"
                                                          :name "abc"}])))))

(deftest update-organizations
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/organizations.json"
                               :req {:params {:organizations [{:code "org1"
                                                               :name "ORG-A"}
                                                              {:code "new"
                                                               :name "new-organization"
                                                               :parentCode "org1"
                                                               :description ""}
                                                              {:code "ABC"
                                                               :description "abc"}]}}}
                              nil)
         (async/<!! (user/update-organizations h/fake-conn [{:code "org1"
                                                             :name "ORG-A"}
                                                            {:code "new"
                                                             :name "new-organization"
                                                             :parentCode "org1"
                                                             :description ""}
                                                            {:code "ABC"
                                                             :description "abc"}])))))

(deftest delete-organizations
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/organizations.json"
                               :req {:params {:codes ["code1" "code2"]}}}
                              nil)
         (async/<!! (user/delete-organizations h/fake-conn ["code1" "code2"])))))

(deftest update-org-codes
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/organizations/codes.json"
                               :req {:params {:codes [{:currentCode "old"
                                                       :newCode "new"}
                                                      {:currentCode "code1"
                                                       :newCode "code2"}]}}}
                              nil)
         (async/<!! (user/update-organization-codes h/fake-conn [{:currentCode "old"
                                                                  :newCode "new"}
                                                                 {:currentCode "code1"
                                                                  :newCode "code2"}])))))

(deftest update-user-services
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/users/services.json"
                               :req {:params {:users [{:code "user1"
                                                       :services ["kintone"
                                                                  "garoon"
                                                                  "office"
                                                                  "mailwise"
                                                                  "secure_access"]}
                                                      {:code "user2"
                                                       :services []}
                                                      {:code "user3"
                                                       :services ["kintone"]}]}}}
                              nil)
         (async/<!! (user/update-user-services h/fake-conn [{:code "user1"
                                                             :services ["kintone"
                                                                        "garoon"
                                                                        "office"
                                                                        "mailwise"
                                                                        "secure_access"]}
                                                            {:code "user2"
                                                             :services []}
                                                            {:code "user3"
                                                             :services ["kintone"]}])))))

(deftest get-groups
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/groups.json"
                               :req {:params {}}}
                              nil)
         (async/<!! (user/get-groups h/fake-conn {}))))
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/groups.json"
                               :req {:params {:ids [1 2 3]
                                              :offset 2
                                              :size 10}}}
                              nil)
         (async/<!! (user/get-groups h/fake-conn {:ids [1 2 3]
                                                  :offset 2
                                                  :size 10}))))
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/groups.json"
                               :req {:params {:codes ["a" "b"]
                                              :offset 2
                                              :size 10}}}
                              nil)
         (async/<!! (user/get-groups h/fake-conn {:codes ["a" "b"]
                                                  :offset 2
                                                  :size 10})))))

(deftest get-user-organizations
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/user/organizations.json"
                               :req {:params {:code "user1"}}}
                              nil)
         (async/<!! (user/get-user-organizations h/fake-conn "user1")))))

(deftest get-user-groups
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/user/groups.json"
                               :req {:params {:code "user1"}}}
                              nil)
         (async/<!! (user/get-user-groups h/fake-conn "user1")))))

(deftest get-organization-users
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/organization/users.json"
                               :req {:params {:code "org1"}}}
                              nil)
         (async/<!! (user/get-organization-users h/fake-conn "org1" {}))))
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/organization/users.json"
                               :req {:params {:code "org1"
                                              :offset 10
                                              :size 5}}}
                              nil)
         (async/<!! (user/get-organization-users h/fake-conn "org1" {:offset 10 :size 5})))))

(deftest get-group-users
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/group/users.json"
                               :req {:params {:code "group1"}}}
                              nil)
         (async/<!! (user/get-group-users h/fake-conn "group1" {}))))
  (is (= (t/->KintoneResponse {:url "https://test.kintone.com/v1/group/users.json"
                               :req {:params {:code "group1"
                                              :offset 10
                                              :size 5}}}
                              nil)
         (async/<!! (user/get-group-users h/fake-conn "group1" {:offset 10 :size 5})))))

(deftest get-all-users
  (testing "query by user code"
    (let [ncall (atom 0)]
      (with-redefs [user/get-users
                    (fn [& _]
                      (let [c (async/chan)]
                        (swap! ncall inc)
                        (case @ncall
                          1 (async/put! c (t/->KintoneResponse {:users [{:id 1} {:id 2}]}
                                                               nil))
                          2 (async/put! c (t/->KintoneResponse {:users [{:id 3}]}
                                                               nil)))
                        c))]
        (is (= (t/->KintoneResponse {:users [{:id 1} {:id 2}]} nil)
               (async/<!! (user/get-all-users h/fake-conn {:codes (map str (range 100))}))))))

    (let [ncall (atom 0)]
      (with-redefs [user/get-users
                    (fn [& _]
                      (let [c (async/chan)]
                        (swap! ncall inc)
                        (case @ncall
                          1 (async/put! c (t/->KintoneResponse {:users [{:id 1} {:id 2}]}
                                                               nil))
                          2 (async/put! c (t/->KintoneResponse {:users [{:id 3}]}
                                                               nil))
                          3 (async/put! c (t/->KintoneResponse {:users [{:id 4}]}
                                                               nil)))
                        c))]
        (is (= (t/->KintoneResponse {:users [{:id 1}
                                             {:id 2}
                                             {:id 3}]} nil)
               (async/<!! (user/get-all-users h/fake-conn {:codes (map str (range 101))})))))))

  (testing "query by user id"
    (let [ncall (atom 0)]
      (with-redefs [user/get-users
                    (fn [& _]
                      (let [c (async/chan)]
                        (swap! ncall inc)
                        (case @ncall
                          1 (async/put! c (t/->KintoneResponse {:users [{:id 1} {:id 2}]}
                                                               nil))
                          2 (async/put! c (t/->KintoneResponse {:users [{:id 3}]}
                                                               nil)))
                        c))]
        (is (= (t/->KintoneResponse {:users [{:id 1} {:id 2}]} nil)
               (async/<!! (user/get-all-users h/fake-conn {:ids (range 100)}))))))

    (let [ncall (atom 0)]
      (with-redefs [user/get-users
                    (fn [& _]
                      (let [c (async/chan)]
                        (swap! ncall inc)
                        (case @ncall
                          1 (async/put! c (t/->KintoneResponse {:users [{:id 1} {:id 2}]}
                                                               nil))
                          2 (async/put! c (t/->KintoneResponse {:users [{:id 3}]}
                                                               nil))
                          3 (async/put! c (t/->KintoneResponse {:users [{:id 4}]}
                                                               nil)))
                        c))]
        (is (= (t/->KintoneResponse {:users [{:id 1}
                                             {:id 2}
                                             {:id 3}]} nil)
               (async/<!! (user/get-all-users h/fake-conn {:ids (range 101)})))))))

  (testing "no query"
    (let [ncall (atom 0)]
      (with-redefs [user/get-users
                    (fn [& _]
                      (let [c (async/chan)]
                        (swap! ncall inc)
                        (case @ncall
                          1 (async/put! c (t/->KintoneResponse
                                           {:users (map #(assoc {} :id %) (range 100))}
                                           nil))
                          2 (async/put! c (t/->KintoneResponse {:users []}
                                                               nil)))
                        c))]
        (is (= 100
               (-> (async/<!! (user/get-all-users h/fake-conn {}))
                   :res
                   :users
                   count)))))

    (let [ncall (atom 0)]
      (with-redefs [user/get-users
                    (fn [& _]
                      (let [c (async/chan)]
                        (swap! ncall inc)
                        (if (< @ncall 3)
                          (async/put! c (t/->KintoneResponse
                                         {:users (map #(assoc {} :id (+ (* 100 @ncall) %))
                                                      (range 100))}
                                         nil))
                          (async/put! c (t/->KintoneResponse {:users [{:id 1000} {:id 1500}]}
                                                             nil)))
                        c))]
        (is (= 202
               (-> (async/<!! (user/get-all-users h/fake-conn {}))
                   :res
                   :users
                   count)))))))

(deftest get-all-organizations
  (testing "query by user code"
    (let [ncall (atom 0)]
      (with-redefs [user/get-organizations
                    (fn [& _]
                      (let [c (async/chan)]
                        (swap! ncall inc)
                        (case @ncall
                          1 (async/put! c (t/->KintoneResponse {:organizations [{:id 1} {:id 2}]}
                                                               nil))
                          2 (async/put! c (t/->KintoneResponse {:organizations [{:id 3}]}
                                                               nil)))
                        c))]
        (is (= (t/->KintoneResponse {:organizations [{:id 1} {:id 2}]} nil)
               (async/<!! (user/get-all-organizations h/fake-conn {:codes (map str (range 100))}))))))

    (let [ncall (atom 0)]
      (with-redefs [user/get-organizations
                    (fn [& _]
                      (let [c (async/chan)]
                        (swap! ncall inc)
                        (case @ncall
                          1 (async/put! c (t/->KintoneResponse {:organizations [{:id 1} {:id 2}]}
                                                               nil))
                          2 (async/put! c (t/->KintoneResponse {:organizations [{:id 3}]}
                                                               nil))
                          3 (async/put! c (t/->KintoneResponse {:organizations [{:id 4}]}
                                                               nil)))
                        c))]
        (is (= (t/->KintoneResponse {:organizations [{:id 1}
                                                     {:id 2}
                                                     {:id 3}]} nil)
               (async/<!! (user/get-all-organizations h/fake-conn {:codes (map str (range 101))})))))))

  (testing "query by user id"
    (let [ncall (atom 0)]
      (with-redefs [user/get-organizations
                    (fn [& _]
                      (let [c (async/chan)]
                        (swap! ncall inc)
                        (case @ncall
                          1 (async/put! c (t/->KintoneResponse {:organizations [{:id 1} {:id 2}]}
                                                               nil))
                          2 (async/put! c (t/->KintoneResponse {:organizations [{:id 3}]}
                                                               nil)))
                        c))]
        (is (= (t/->KintoneResponse {:organizations [{:id 1} {:id 2}]} nil)
               (async/<!! (user/get-all-organizations h/fake-conn {:ids (range 100)}))))))

    (let [ncall (atom 0)]
      (with-redefs [user/get-organizations
                    (fn [& _]
                      (let [c (async/chan)]
                        (swap! ncall inc)
                        (case @ncall
                          1 (async/put! c (t/->KintoneResponse {:organizations [{:id 1} {:id 2}]}
                                                               nil))
                          2 (async/put! c (t/->KintoneResponse {:organizations [{:id 3}]}
                                                               nil))
                          3 (async/put! c (t/->KintoneResponse {:organizations [{:id 4}]}
                                                               nil)))
                        c))]
        (is (= (t/->KintoneResponse {:organizations [{:id 1}
                                                     {:id 2}
                                                     {:id 3}]} nil)
               (async/<!! (user/get-all-organizations h/fake-conn {:ids (range 101)})))))))

  (testing "no query"
    (let [ncall (atom 0)]
      (with-redefs [user/get-organizations
                    (fn [& _]
                      (let [c (async/chan)]
                        (swap! ncall inc)
                        (case @ncall
                          1 (async/put! c (t/->KintoneResponse
                                           {:organizations (map #(assoc {} :id %) (range 100))}
                                           nil))
                          2 (async/put! c (t/->KintoneResponse {:organizations []}
                                                               nil)))
                        c))]
        (is (= 100
               (-> (async/<!! (user/get-all-organizations h/fake-conn {}))
                   :res
                   :organizations
                   count)))))

    (let [ncall (atom 0)]
      (with-redefs [user/get-organizations
                    (fn [& _]
                      (let [c (async/chan)]
                        (swap! ncall inc)
                        (if (< @ncall 3)
                          (async/put! c (t/->KintoneResponse
                                         {:organizations (map #(assoc {} :id (+ (* 100 @ncall) %))
                                                              (range 100))}
                                         nil))
                          (async/put! c (t/->KintoneResponse {:organizations [{:id 1000} {:id 1500}]}
                                                             nil)))
                        c))]
        (is (= 202
               (-> (async/<!! (user/get-all-organizations h/fake-conn {}))
                   :res
                   :organizations
                   count)))))))

(deftest get-all-groups
  (testing "query by user code"
    (let [ncall (atom 0)]
      (with-redefs [user/get-groups
                    (fn [& _]
                      (let [c (async/chan)]
                        (swap! ncall inc)
                        (case @ncall
                          1 (async/put! c (t/->KintoneResponse {:groups [{:id 1} {:id 2}]}
                                                               nil))
                          2 (async/put! c (t/->KintoneResponse {:groups [{:id 3}]}
                                                               nil)))
                        c))]
        (is (= (t/->KintoneResponse {:groups [{:id 1} {:id 2}]} nil)
               (async/<!! (user/get-all-groups h/fake-conn {:codes (map str (range 100))}))))))

    (let [ncall (atom 0)]
      (with-redefs [user/get-groups
                    (fn [& _]
                      (let [c (async/chan)]
                        (swap! ncall inc)
                        (case @ncall
                          1 (async/put! c (t/->KintoneResponse {:groups [{:id 1} {:id 2}]}
                                                               nil))
                          2 (async/put! c (t/->KintoneResponse {:groups [{:id 3}]}
                                                               nil))
                          3 (async/put! c (t/->KintoneResponse {:groups [{:id 4}]}
                                                               nil)))
                        c))]
        (is (= (t/->KintoneResponse {:groups [{:id 1}
                                              {:id 2}
                                              {:id 3}]} nil)
               (async/<!! (user/get-all-groups h/fake-conn {:codes (map str (range 101))})))))))

  (testing "query by user id"
    (let [ncall (atom 0)]
      (with-redefs [user/get-groups
                    (fn [& _]
                      (let [c (async/chan)]
                        (swap! ncall inc)
                        (case @ncall
                          1 (async/put! c (t/->KintoneResponse {:groups [{:id 1} {:id 2}]}
                                                               nil))
                          2 (async/put! c (t/->KintoneResponse {:groups [{:id 3}]}
                                                               nil)))
                        c))]
        (is (= (t/->KintoneResponse {:groups [{:id 1} {:id 2}]} nil)
               (async/<!! (user/get-all-groups h/fake-conn {:ids (range 100)}))))))

    (let [ncall (atom 0)]
      (with-redefs [user/get-groups
                    (fn [& _]
                      (let [c (async/chan)]
                        (swap! ncall inc)
                        (case @ncall
                          1 (async/put! c (t/->KintoneResponse {:groups [{:id 1} {:id 2}]}
                                                               nil))
                          2 (async/put! c (t/->KintoneResponse {:groups [{:id 3}]}
                                                               nil))
                          3 (async/put! c (t/->KintoneResponse {:groups [{:id 4}]}
                                                               nil)))
                        c))]
        (is (= (t/->KintoneResponse {:groups [{:id 1}
                                              {:id 2}
                                              {:id 3}]} nil)
               (async/<!! (user/get-all-groups h/fake-conn {:ids (range 101)})))))))

  (testing "no query"
    (let [ncall (atom 0)]
      (with-redefs [user/get-groups
                    (fn [& _]
                      (let [c (async/chan)]
                        (swap! ncall inc)
                        (case @ncall
                          1 (async/put! c (t/->KintoneResponse
                                           {:groups (map #(assoc {} :id %) (range 100))}
                                           nil))
                          2 (async/put! c (t/->KintoneResponse {:groups []}
                                                               nil)))
                        c))]
        (is (= 100
               (-> (async/<!! (user/get-all-groups h/fake-conn {}))
                   :res
                   :groups
                   count)))))

    (let [ncall (atom 0)]
      (with-redefs [user/get-groups
                    (fn [& _]
                      (let [c (async/chan)]
                        (swap! ncall inc)
                        (if (< @ncall 3)
                          (async/put! c (t/->KintoneResponse
                                         {:groups (map #(assoc {} :id (+ (* 100 @ncall) %))
                                                       (range 100))}
                                         nil))
                          (async/put! c (t/->KintoneResponse {:groups [{:id 1000} {:id 1500}]}
                                                             nil)))
                        c))]
        (is (= 202
               (-> (async/<!! (user/get-all-groups h/fake-conn {}))
                   :res
                   :groups
                   count)))))))

(deftest get-all-organization-users
  (let [ncall (atom 0)]
    (with-redefs [user/get-organization-users
                  (fn [& _]
                    (let [c (async/chan)]
                      (swap! ncall inc)
                      (case @ncall
                        1 (async/put! c (t/->KintoneResponse
                                         {:userTitles (map #(assoc {} :id %) (range 100))}
                                         nil))
                        2 (async/put! c (t/->KintoneResponse {:userTitles []}
                                                             nil)))
                      c))]
      (is (= 100
             (-> (async/<!! (user/get-all-organization-users h/fake-conn "code"))
                 :res
                 :userTitles
                 count)))))

  (let [ncall (atom 0)]
    (with-redefs [user/get-organization-users
                  (fn [& _]
                    (let [c (async/chan)]
                      (swap! ncall inc)
                      (if (< @ncall 3)
                        (async/put! c (t/->KintoneResponse
                                       {:userTitles (map #(assoc {} :id (+ (* 100 @ncall) %))
                                                         (range 100))}
                                       nil))
                        (async/put! c (t/->KintoneResponse {:userTitles [{:id 1000} {:id 1500}]}
                                                           nil)))
                      c))]
      (is (= 202
             (-> (async/<!! (user/get-all-organization-users h/fake-conn "code"))
                 :res
                 :userTitles
                 count))))))

(deftest get-all-group-users
  (let [ncall (atom 0)]
    (with-redefs [user/get-group-users
                  (fn [& _]
                    (let [c (async/chan)]
                      (swap! ncall inc)
                      (case @ncall
                        1 (async/put! c (t/->KintoneResponse
                                         {:users (map #(assoc {} :id %) (range 100))}
                                         nil))
                        2 (async/put! c (t/->KintoneResponse {:users []}
                                                             nil)))
                      c))]
      (is (= 100
             (-> (async/<!! (user/get-all-group-users h/fake-conn "code"))
                 :res
                 :users
                 count)))))

  (let [ncall (atom 0)]
    (with-redefs [user/get-group-users
                  (fn [& _]
                    (let [c (async/chan)]
                      (swap! ncall inc)
                      (if (< @ncall 3)
                        (async/put! c (t/->KintoneResponse
                                       {:users (map #(assoc {} :id (+ (* 100 @ncall) %))
                                                    (range 100))}
                                       nil))
                        (async/put! c (t/->KintoneResponse {:users [{:id 1000} {:id 1500}]}
                                                           nil)))
                      c))]
      (is (= 202
             (-> (async/<!! (user/get-all-group-users h/fake-conn "code"))
                 :res
                 :users
                 count))))))
