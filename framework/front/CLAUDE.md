# front: a REST layer over any module

Spec 02, section 7 ("The other way round"), spec 09, sections 5 and 6, and `docs/history/parts-plan.md`, step 2. It depends only on `access`, and uses the JDK's own web server, so that whatever it is put in front of needs nothing more.

- `RestFront.start(handler, form, path, address)`. The caller chooses the address, so that nothing is opened to a network by accident: a loopback address is for this computer only.
- **The front doesn't check a request against its schema.** The module does the checking, or the two would refuse differently. It refuses only what it can't read: a name given twice, something that isn't JSON, more than `MOST` bytes.
- `RestForm.of(request, schema)`: `GET` if every property is a string, else `POST`. A schema that doesn't list its properties is a `POST`, since they may be anything. A different rule is a new version of the recipe (the plan, decision 2).
- 200 is an answer, 400 a refusal, 500 a module that broke (thrown, or a null reply). `AdapterBinding` reads all three the same way, and a test joins the two.
- `FrontCheck.run(module, form, front, questions)` compares answers as they are *said* (written and read again), since Java has several kinds of number. `surprises` are where the module didn't do what its owner said, and they fail it even if both answers match. `untold` (aspects besides the answer, such as `quality`) doesn't fail it.
- `Questions.beside(class)` reads `questions.yaml` from the package of the class that starts the module, so a build and its questions can't come apart. The catalogue doesn't mention them. `settings` there are samples: some text, or `{ file: name }` for a file beside it, which `settings(dir)` writes out so that the module can be given its path. A number needs quotes.
- `Starter` (in `access`, so a module needn't depend on this part) is what the catalogue's `module.starts` names, for Java. `Starters` (also in `access`) finds one by its name, for `../making`'s test and for `Serve`.
- `Serve` is a program of its own. It reads one JSON object (`Serve.What`) from standard input, never the command line, since a setting may be private. It listens on loopback only. If it can't start, the last line it prints is the reason, which `../making` repeats.
- The four-argument `start` has no `/health` or `/meta`. The one that is given an `InstanceRef` has both, with its `parts`. No module may use those two paths.
- `RestForm.path`, `access` and `inWords` say how a module is asked: the path is its name, and `access` is what goes in the filled recipe's catalogue entry, for `AdapterBinding`.
- The JDK's server answers `HEAD` itself, and logs a warning if it is told a length, which is why `RestFront.handle` has a case for it.
- The tests' modules are each in a package of their own, because the questions are found beside them.
