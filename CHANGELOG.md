# Change Log

## Unreleased
### Changed
- Java 24 or later is now recommended instead of Java 21 or later. The code is unchanged.
  - On Java 21 to 23, requests may stop for minutes when more requests than the limit of the connection pool
    are sent at the same time. See "Java 21 to 23" in the README for the cause and the workarounds.

## 0.7.264
### Added
- `kintone-client.record/file-download` accepts `:lazy-stream` as the `as` argument.
  It returns an `InputStream` that reads the file from the connection as you read it,
  so a large file is not read into memory as a whole.
  - You must close the stream. It holds a connection of the pool until then.
  - The other values, including `:stream` and `:reader`, still read the whole file into memory
    before the response is returned.

## 0.7.256
### Added
- Add the `:connection-pool` option to `kintone-client.connection/new-connection`
  and the functions `make-connection-pool` and `close-connection-pool` of `kintone-client.connection`.
  - Connections are reused through a pool shared by all `Connection` objects by default (see Changed).
  - Pass a pool made by `make-connection-pool` to use it instead of the shared one,
    or `false` to open a new connection for every request as before.
  - Close a pool you made with `close-connection-pool` when it is no longer used.
- Add the `:connection-request-timeout` option to `kintone-client.connection/new-connection`.
  It is the time to wait for a connection from the pool when all connections to the domain are in use.
  The default is 30 seconds.
- Add the `:retry-count` option to `kintone-client.connection/new-connection`. The default is 0, which sends nothing again.
  - A request is sent again, up to that many times, when kintone responds with 429 (too many concurrent requests) or 503.
    A request that only reads is also sent again on 502 and 504, except getting records by a cursor,
    because every call moves the cursor forward.
  - It waits 1, 2, 4, 8 and then 10 seconds before sending again.
  - A failure without an HTTP status, such as a timeout, and a file upload from a stream are not sent again.

### Changed
- Use Clojure CLI (`deps.edn`) and [build.edn](https://github.com/liquidz/build.edn) instead of Leiningen to build and release.
  - The version is now `0.7.<the number of commits>`.
- Bump dependencies.
  - `org.clojure/clojure` 1.11.2 -> 1.12.8
  - `org.clojure/core.async` 1.6.681 -> 1.9.865
    - `go` blocks no longer run on the fixed thread pool of 8 threads, and the system property
      `clojure.core.async.pool-size` has no effect any more.
  - `clj-http` 3.12.3 -> 3.13.1
    - `kintone-client.record/file-download` with `:auto` as the `as` argument returns parsed XML
      instead of a string when the content type of the file is `text/xml`.
    - `kintone-client.record/file-upload` ignores a `Content-Type` header given by `:headers` of the connection,
      which used to break the multipart request.
  - `cheshire` 5.13.0 -> 6.2.1
- Requests are sent with blocking I/O on `clojure.core.async/io-thread` (a virtual thread on Java 21 or later)
  instead of the non-blocking client of clj-http.
  The API functions and their arguments are unchanged, but the following differs.
  - Connections to kintone are kept alive and reused through a connection pool shared by all `Connection` objects.
    You get this without any change. A connection is reused only for the same domain.
    A connection that has not been used for 60 seconds is closed when the next request is sent.
  - At most 100 requests per domain, and 1000 in total, are sent at the same time through the shared pool.
    A request over the limit waits for a connection for 30 seconds (`:connection-request-timeout`)
    and then fails with `:status -1`. Requests used to be all sent at once.
  - The channel returned by every API function is closed after the response is delivered.
  - `:status-text` of an error that has no HTTP status (`:status -1`) may differ,
    for example `Read timed out` on a socket timeout.
  - Java 21 or later is recommended. On older versions every running request uses a platform thread.

### Fixed
- `kintone-client.record/file-download` never returned a response when kintone responded with a JSON error.

### Breaking
- Drop ClojureScript support. kintone-client is now a Clojure only library.
  - All namespaces except `kintone-client.constant.path.*` are `.clj` files and can no longer be required from ClojureScript.
  - Remove the `:timeout` option (ClojureScript only) from `kintone-client.connection/new-connection` and the `timeout` field from the `Connection` record.
  - `:domain` is always required for `new-connection`.
  - Remove the zero-arity `kintone-client.authentication/new-auth` and the 3-arity `kintone-client.record/file-upload` that were available only on ClojureScript.
  - `cljs-ajax` and ClojureScript are no longer `provided` dependencies.
- The positional arguments of `kintone-client.connection/->Connection` changed, because the fields of the `Connection` record changed.
  `new-connection` is not affected.
  - Before: `auth domain guest-space-id handler error-handler connection-timeout socket-timeout timeout headers`
  - Now: `auth domain guest-space-id handler error-handler connection-timeout socket-timeout headers connection-pool connection-request-timeout retry-count`

## 0.6.3
### Added
- Add support for User API token authentication with Bearer authorization header. ([#23](https://github.com/toyokumo/kintone-client/pull/23))

## 0.6.2
### Changed
- Make `re-base-url` to public. ([#21](https://github.com/toyokumo/kintone-client/pull/21))

## 0.6.1
### Changed
- Bump outdated dependencies. ([#20](https://github.com/toyokumo/kintone-client/pull/20))

## 0.6.0
### Added
- Add support App API ([#15](https://github.com/toyokumo/kintone-client/pull/15))
- Add support User API ([#16](https://github.com/toyokumo/kintone-client/pull/16))

## 0.5.1
### Changed
- Bump clj-http to `3.10.1`.

### Fixed
- Fixed `kintone-client.record/file-upload` to work correctly with multibyte filename.

## 0.5.0
### Fixed
- Add CSRF Token and `X-Requested-With` header to each request of connection of ClojureScript ([#12](https://github.com/toyokumo/kintone-client/pull/12))
### Breaking
- Rename this project `kintone-client` instead of `kintone-clj`

## 0.4.0
### Added
- See Content-Type of the error response ([#9](https://github.com/toyokumo/kintone-client/pull/9))
- Add `handler` and `error-handler` options to `new-connection` ([#10](https://github.com/toyokumo/kintone-client/pull/10))

## 0.3.0
### Added
- Add support App API ([#8](https://github.com/toyokumo/kintone-client/pull/8))

## 0.2.0
### Added
- Add some tests only work on dev profile ([#4](https://github.com/toyokumo/kintone-client/pull/4))
- Add URL utilities that is copied from [cybozu-http-clj](https://github.com/ayato-p/cybozu-http-clj/blob/master/src/cybozu_http/kintone/url.clj) ([#5](https://github.com/toyokumo/kintone-client/pull/5))

### Breaking
- Make it always `true` the value of `totalCount` which is used on `get-records-by-query` API ([#6](https://github.com/toyokumo/kintone-client/pull/6))

### Fixed
- Improve some documents ([#7](https://github.com/toyokumo/kintone-client/pull/7))

## 0.1.2
### Added
- Add as argument to `file-downlaod` API ([#1](https://github.com/toyokumo/kintone-client/pull/1))

### Fixed
- `totalCount` case on `get-records-by-query` ([#2](https://github.com/toyokumo/kintone-client/pull/2))

### Breaking
- (Only Clojure) Change `file-download` default response body type from String to byte array ([#1](https://github.com/toyokumo/kintone-client/pull/1))

## 0.1.1 - 2019-09-04
### Fixed
- Make dynamic function name surrounded by `*`

## 0.1.0 - 2019-09-04

Initial public version.

### Added
- SDK of kintone Record API
