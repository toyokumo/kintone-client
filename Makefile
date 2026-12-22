.PHONY: test

lint:
	clj-kondo --lint src:test

format-check:
	cljstyle check --report -v

clean:
	lein clean

test:
	lein do clean, test
