.PHONY: lint
lint:
	clj-kondo --lint src:test

.PHONY: format-check
format-check:
	cljstyle check --report -v

.PHONY: clean
clean:
	rm -rf target

.PHONY: test
test:
	clojure -M:dev:test

.PHONY: install
install:
	clojure -T:build install

.PHONY: outdated
outdated:
	clojure -M:outdated
