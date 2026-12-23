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

- `kintone-client.authentication` : Make Auth object.
- `kintone-client.connection` : Make connection object.
- `kintone-client.types` : Type definitions such as response object.
- `kintone-client.record` : kintone REST Record API.
- `kintone-client.app` : kintone REST App API.
- `kintone-client.user`: cybozu.com User API. (API Tokens cannot be used with user API.)
- `kintone-client.url`: kintone url utilities.

## Usage

Follow the steps below.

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
```

Java 24 or later is recommended. Each request runs on a virtual thread on Java 21 or later,
but Java 21 to 23 have [a limitation](#java-21-to-23).
On Java 20 or older every running request uses a platform thread.

#### Connection pool

You do not need to set up anything. Connections to kintone are kept alive and reused
through a pool shared by all `Connection` objects, which makes consecutive requests faster.

The shared pool works as follows.

- A connection is reused only for the same domain.
- At most 100 requests per domain, which is the limit of concurrent requests of kintone, and 1000 in total
  are sent at the same time. A request over the limit waits for a connection.
- A connection that has not been used for 60 seconds is closed when the next request is sent.

Only when you want to change this behavior, pass `:connection-pool` to `new-connection`.

```clojure
;; Use a pool of your own instead of the shared one,
;; for example to change the limits or to use a client certificate.
;; The options are those of clj-http.conn-mgr/make-reusable-conn-manager, and all optional.
;;   :default-per-route - max connections per domain (default 100)
;;   :threads           - max connections in total (default 1000)
;;   :timeout           - lifetime of a connection in seconds (default 300)
(def pool (conn/make-connection-pool {:default-per-route 10}))
(conn/new-connection {:auth (auth/new-auth {:api-token "xyz.."})
                      :domain "sample.kintone.com"
                      :connection-pool pool})

;; kintone-client never closes a pool you made. Close it when it is no longer used
(conn/close-connection-pool pool)

;; Use no pool, which opens a new connection for every request
(conn/new-connection {:auth (auth/new-auth {:api-token "xyz.."})
                      :domain "sample.kintone.com"
                      :connection-pool false})
```

#### Java 21 to 23

On Java 21 to 23, requests may stop for minutes when more requests than the limit of the pool
(100 per domain by default) are sent at the same time
and about as many of them as CPU cores, or more, are waiting for a connection.
Java 24 or later does not have this problem, nor does Java 20 or older, which has no virtual threads.

The pool of Apache HttpClient waits for a connection inside `synchronized`. Before Java 24
([JEP 491](https://openjdk.org/jeps/491)), a virtual thread waiting there does not release its carrier thread.
There are only as many carrier threads as CPU cores by default. When waiting requests occupy all of them,
the requests that already have a connection cannot proceed either, so no connection returns to the pool.
`:connection-request-timeout` does not prevent this,
because a request that has not got a carrier thread yet has not started to count the time.

If you cannot use Java 24 or later, do one of the following.

- Keep the number of requests sent at the same time within the limit of the pool.
  A stream of `:lazy-stream` that is not closed yet counts as one of them.
- Give the JVM at least as many carrier threads as the requests sent at the same time.
  This applies to all virtual threads in the process.

  ```
  -Djdk.virtualThreadScheduler.parallelism=300 -Djdk.virtualThreadScheduler.maxPoolSize=300
  ```

#### Timeouts

All of them are in milliseconds. A request that times out fails with `:status -1`.

| Option | The time to wait for | Default |
| ------ | -------------------- | ------- |
| `:connection-timeout` | establishing the connection with kintone | 10 seconds |
| `:connection-request-timeout` | a connection from the pool when all connections to the domain are in use | 30 seconds |
| `:socket-timeout` | data after the connection is established | 30 seconds |

```clojure
(conn/new-connection {:auth (auth/new-auth {:api-token "xyz.."})
                      :domain "sample.kintone.com"
                      :connection-timeout 5000
                      :connection-request-timeout 60000
                      :socket-timeout 60000})
```

#### Retry

Nothing is sent again by default. With `:retry-count`, a request is sent again, up to that many times,
when kintone responds with an HTTP status that the request may succeed after.

- 429 (too many concurrent requests) and 503: every request.
- 502 and 504: only a request that reads, except getting records by a cursor.
  kintone may have processed the request already, so a request that writes is not sent again.
- Other statuses, and a failure without an HTTP status such as a timeout, are not sent again.
- A file upload from a stream (`InputStream`) is never sent again, even on 429 and 503,
  because the stream cannot be read twice.

It waits 1, 2, 4, 8 and then 10 seconds before sending again, so it waits 7 seconds in total
with `:retry-count 3`. The time each attempt takes comes on top of that, and the timeouts apply to every attempt.

```clojure
(conn/new-connection {:auth (auth/new-auth {:api-token "xyz.."})
                      :domain "sample.kintone.com"
                      :retry-count 3})
```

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
  ;; Every API response is kintone-client.types/KintoneResponse
  (if (:err res)
    (println "Something bad happened" (:err res))
    (:res res)))
;; success => {:record {:$id {:type "__ID__", :value "1"} ...}
;; fail => {:status 404
;;          :status-text "404"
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

### Download a large file
`file-download` reads the whole file into memory before it returns the response,
even when `:stream` or `:reader` is given as the last argument.
Give `:lazy-stream` to read the file little by little instead.
```clojure
(require '[clojure.java.io :as io])

(let [{:keys [res err]} (async/<!! (record/file-download conn file-key :lazy-stream))]
  (if err
    (println "Something bad happened" err)
    ;; You must close the stream
    (with-open [in res]
      (io/copy in (io/file "large-file.zip")))))
```
- The stream holds a connection of the pool until it is closed. A stream left open may hold it forever,
  and requests fail when no connection is left in the pool.
- Closing the stream halfway receives the rest of the file before it returns.
- An error response of kintone is returned as `:err` as usual,
  but a failure while reading the stream, such as a timeout, is thrown as an exception by the stream.
- When the connection has a `:handler`, the stream is the `:body` of the response it receives.
  The stream must be closed also when the handler does not return it.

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
- import dev-resources/kintone-client-test.zip to make an app for the tests.
  Do not use an app that has records you need: the tests delete all records in the app.
- create kintone space (the tests create many apps in this space)
- fill dev-resources/config.edn. `:domain` is the full domain name such as `sample.cybozu.com`
```edn
{:auth {:basic {:username "username" :password "password"}
        :api-token "api-token"}
 :domain "sample.cybozu.com"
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
1. Opens and merges a pull request which adds the version heading to `CHANGELOG.md`.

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
