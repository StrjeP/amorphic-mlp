# docker-reader: what Docker says, through two lenses

Spec 10, section 8, and `docs/history/places-plan.md`, step 3 (decisions 3 to 5). Plain Java, with a command (`Main`, started by `read-docker`, which builds it first). Nothing else depends on it, and the inventory only ever sees the file it writes.

- **Docker → `Sorted` → `Item` → `Lenses` → `PlatformReport`.** `Docker.Answers` holds everything, passwords included. It stays in memory, prints as nothing, and is never written down. Error messages never repeat an answer.
- `Sorted` *moves* each fact to a name of its own, so it is in one place only. It hides nothing: that is the lens's job. If the lens should show something new, move it out of `rest` in `Sorted`, add it to the lens, and give the lens a new version. Any edit to a lens's file means that everybody has to agree again.
- **`ReaderTest.nothingElseThatDockerSaysMakesAnyDifference`** changes everything in the recorded answers, one value at a time, and lists what makes a difference to the report. A new entry in that list needs a reason.
- `Proof` is the evidence shown to whoever agrees. It is worked out from `recorded/`, which is in the main resources for that reason. `recorded/README.md` says what was changed in it: `docker info` includes the home folder of whoever asks, so never commit a fresh one as it is.
- Two agreements, by two people: `--as owner` (the lenses' owner) and `--as computer`. The containers are one `Item.Group`, `pkg:docker.container/*?computer=<name>`.
- `Docker.ask` has the only commands it can give, all of them questions. `docker stats` takes about two seconds, and isn't asked if nothing runs. A container that goes between two questions is left out.
- **Held is always 0**, since Docker sets nothing aside. A limit of 0 in Docker means no limit. Processors can be limited in three ways, and `Measured.processors` takes the smallest. What can't be read is null, and never a guess.
- `none` and `host` are in Docker's list of networks, and aren't networks. `bridge` is one, and every computer has it, so it is reported until the catalogue has an entry for it.
- The kind `place.docker.network` isn't in the catalogue's root. A catalogue adds it: the entry is on the page, and `ReadmeTest` checks that it works, all the way into the inventory.
- `docker info` exits with an error if Docker isn't running, though some versions only say so inside the answer (`ServerErrors`). Both are handled.
- No demo's containers have the label `dev.amorphic.instance` yet, so they show as nobody we know. That waits until the newcomer has finished with the pricing demo.
