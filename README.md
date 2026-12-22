# kintone-client

A [kintone](https://www.kintone.com) client for Clojure.

[![Lint and Test](https://github.com/toyokumo/kintone-client/actions/workflows/lint-and-test.yml/badge.svg)](https://github.com/toyokumo/kintone-client/actions/workflows/lint-and-test.yml)
[![cljdoc badge](https://cljdoc.org/badge/toyokumo/kintone-client)](https://cljdoc.org/d/toyokumo/kintone-client/CURRENT)
[![Clojars Project](https://img.shields.io/clojars/v/toyokumo/kintone-client.svg)](https://clojars.org/toyokumo/kintone-client)

## Overview

The SDK provides an easy way to use kintone API from Clojure.

Every API run asynchronously to use [clj-http](https://github.com/dakrone/clj-http) and
[core.async](https://github.com/clojure/core.async).
They return a channel of core.async.

> **Note**
> ClojureScript support was removed after 0.6.3. Use 0.6.3 or earlier if you need it.
> Only the constant namespaces (`kintone-client.constant.path.*`) are still available from ClojureScript.

- `kintone-client.authentication` : Make Auth object.
- `kintone-client.connection` : Make connection object.
- `kintone-client.types` : Type definitions such as response object.
- `kintone-client.record` : kintone REST Record API.
- `kintone-client.app` : kintone REST App API.
- `kintone-client.user`: cybozu.com User API. (API Tokens cannot be used with user API.)
- `kintone-client.url`: kintone url utilities.

## Usage

Follow bellow the steps.

1. Make `Auth` object
1. Make `Connection` object
1. Call API with `Connection` object

### Make `Auth` object

`Auth` object is used in order to make `Connection` object.

```clojure
(require '[kintone-client.authentication :as auth])

;; API token
(auth/new-auth {:api-token "xyz..."})

;; Basic authentication and password authentication
(auth/new-auth {:basic {:username "basic-username" :password "basic-password"}
                :password {:username "login-name" :password "login-password"}})

;; Basic authentication, password authentication and API token
;; In this case, the API token is going to be ignored,
;; and the basic authentication and the password authentication is going to be used.
(auth/new-auth {:basic {:username "basic-username" :password "basic-password"}
                :password {:username "login-name" :password "login-password"}
                :api-token "xyz..."})

;; User API token (for cybozu.com User API)
(auth/new-auth {:user-api-token "xyz..."})

;; NOTE: Basic authentication and User API token cannot be used together
;; as they both set the Authorization header. Use one or the other.
```

### Make `Connection` object

```clojure
(require '[kintone-client.authentication :as auth])
(require '[kintone-client.connection :as conn])

;; Auth and domain
(conn/new-connection {:auth (auth/new-auth {:api-token "xyz.."})
                      :domain "sample.kintone.com"})

;; To guest space
(conn/new-connection {:auth (auth/new-auth {:api-token "xyz.."})
                      :domain "sample.kintone.com"
                      :guest-space-id 1})

;; Connections to kintone are kept alive and reused through a shared pool by default.
;; Use your own pool instead. The options are optional
(def pool (conn/make-connection-pool {:default-per-route 10}))
(conn/new-connection {:auth (auth/new-auth {:api-token "xyz.."})
                      :domain "sample.kintone.com"
                      :connection-pool pool})

;; Or open a new connection for every request
(conn/new-connection {:auth (auth/new-auth {:api-token "xyz.."})
                      :domain "sample.kintone.com"
                      :connection-pool false})

;; Send a request again, up to 3 times, when kintone responds with
;; 429 (too many concurrent requests) or 503.
;; A request that only reads is also sent again on 502 and 504,
;; except getting records by a cursor.
;; Nothing is sent again by default
(conn/new-connection {:auth (auth/new-auth {:api-token "xyz.."})
                      :domain "sample.kintone.com"
                      :retry-count 3})
```

Requests run on virtual threads, so Java 21 or later is recommended.

### Call API

You should use `Connection` object as the first argument on every API call.

```clojure
(require '[kintone-client.authentication :as auth])
(require '[kintone-client.connection :as conn])
(require '[kintone-client.record :as record])
(require '[clojure.core.async :as async])

(def conn (conn/new-connection {:auth (auth/new-auth {:api-token "xyz.."})
                                :domain "sample.kintone.com"}))

(let [app 1111
      id 1
      ;; Block the thread and get response
      res (async/<!! (record/get-record conn app id))]
  ;; Every API response is kintone-client.types/KintoneResonse
  (if (:err res)
    (log/error "Something bad happen")
    (:res res)))
;; success => {:record {:$id {:type "__ID__", :value "1"} ...}
;; fail => {:status 404
;;          :status-text "Not Found"
;;          :response {:code "GAIA_RE01" ...}}
```

### bulk request
You can do insert, update, delete at once with `bulk-request`.
`bulk-request` can be performed among different apps.
```clojure
(async/<!! (record/bulk-request conn
                                [ ;; NOTE: conn is omitted here.
                                 (record/add-record app {:name {:value "foo"}})
                                 (record/update-record app
                                                       {:id id
                                                        :record {:name {:value "foo"}}})
                                 (record/delete-records app [1 2 3])]))
```
`bulk-request` can be used with:
- add-record
- add-records
- update-record
- update-records
- delete-records
- delete-records-with-revision
- update-record-status
- update-records-status

### url utilities
```clojure
(extract-base-url "https://hoge.cybozu.com/k/12")
;; => "https://hoge.cybozu.com"
(parse-base-url "https://hoge.kintone.com/k/12")
;; => {:domain "kintone.com", :subdomain "hoge"}
(valid-base-url? "https://hoge.cybozu.com/k/12")
;; => true
(extract-app-url "https://hoge.cybozu.com/k/12/show")
;; => "https://hoge.cybozu.com/k/12"
(parse-app-url "https://foo.s.cybozu.com/k/guest/11/1")
;; => {:domain "cybozu.com", :subdomain "foo", :guest-space-id "11", :app-id "1"}
(valid-app-url? "https://hoge.cybozu.com")
;; => true
```

For more information, See [API documents](https://cljdoc.org/d/toyokumo/kintone-client/CURRENT), `test/`, and `dev/test.clj`.

## dev/test.clj
These tests actually interact with a kintone app and space (not included in CI).
These are good examples of the usage of kintone-client.

### How to run
- import dev-resources/kintone-clj-test.zip
- create kintone space (the tests create many apps in this space)
- fill dev-resources/config.edn
```edn
{:auth {:basic {:username "username" :password "password"}
        :api-token "api-token"}
 :domain "domain"
 :app 9999
 :space 99}
```
- try tests

## Development
Tool versions (Java, Clojure CLI, clj-kondo and cljstyle) are pinned in `mise.toml`.
Run `mise install` to install them with [mise](https://mise.jdx.dev/).

```shell
make lint          # clj-kondo
make format-check  # cljstyle
make test          # kaocha
make install       # install the jar to the local maven repository
```

### Release
Run the [Tag and Release](https://github.com/toyokumo/kintone-client/actions/workflows/release.yml) workflow
on the `main` branch from GitHub Actions. It does the following.

1. Deploys the jar to Clojars. The version is `0.7.<the number of commits>` (see `build.edn`).
1. Creates a tag and a GitHub release of the version.
1. Opens a pull request which adds the version heading to `CHANGELOG.md`.

## Note
- kintone-client doesn't convert a camelCase keyword (in kintone REST api response map) into kebab-case.
It costs too much to do so (response map can be so complicated, and keyword can be non-ascii character).

## License

```
Copyright 2019 TOYOKUMO,Inc.

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```

For src/kintone_client/url.clj and test/kintone_client/url_test.clj:

```
MIT License

Copyright (c) 2017 ayato-p

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```
