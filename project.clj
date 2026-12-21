(defproject toyokumo/kintone-client "0.6.3"
  :description "A kintone client for Clojure"
  :url "https://github.com/toyokumo/kintone-client"
  :license {:name "Apache, Version 2.0"
            :url "http://www.apache.org/licenses/LICENSE-2.0"}
  :repositories [["clojars" {:url "https://clojars.org/repo"
                             :sign-releases false}]]
  :dependencies [[org.clojure/clojure "1.11.2"]
                 [org.clojure/core.async "1.6.681"]
                 [clj-http "3.12.3"]
                 [cheshire "5.13.0"]]
  :clean-targets ^{:protect false} ["target"]
  :aliases {"bump-version" ["change" "version" "leiningen.release/bump-version"]}
  :profiles {:dev {:source-paths ["dev"]
                   :dependencies [[nrepl/nrepl "1.1.1"]]}})
