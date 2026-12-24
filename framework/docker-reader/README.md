# docker-reader: what runs on this computer

[The inventory](../inventory-core/README.md) can say where each thing is running, but only if somebody tells it. On a computer that runs its programs with Docker, Docker knows. This asks it.

There are two reasons to be careful. Whoever can talk to Docker can also control everything on the computer, so the inventory never does. And Docker knows too much: ask it about a program, and it gives you every setting the program was started with, passwords included.

So this is a small command of its own, run by somebody who can already use Docker. It only asks, and it looks through a [lens](../lens/README.md).

## What gets out

Here is a computer with three containers on it. (A container is a program packed up with all it needs, as Docker runs it.) This is all that is passed on:

```text
computer office-mac: 4 processors, 4.87 GiB of memory
  network bridge: nothing on it
  network kitchen
    till: using 360 KiB, no limit
        made from kitchen/oven:1.0, 25e8954c55b8
        also on shop
        nobody we know: it doesn't say which instance it is
    pkg:instance/oven: using 476 KiB, allowed 256 MiB
        made from kitchen/oven:1.0, 25e8954c55b8
  network shop
    till: using 360 KiB, no limit
        made from kitchen/oven:1.0, 25e8954c55b8
        also on kitchen
        nobody we know: it doesn't say which instance it is
  on no network
    mixer: stopped
        made from kitchen/oven:1.0, 25e8954c55b8
        nobody we know: it doesn't say which instance it is
```

- **An oven that says which one it is.** Somebody put a label on it, `dev.amorphic.instance=pkg:instance/oven`. That is the only thing that counts as saying so.
- **A till that doesn't.** It is reported as nobody we know, which is worth a look.
- **"Allowed" isn't "set aside".** Docker keeps no memory free for anybody. It will allow a program more than the computer has, so the report says that nothing is held.

The oven was started with a password. It isn't here, and neither is the word "password".

## What stays in

The lens is a page of rules. This is the end of the one for containers:

```yaml
leaves-out:
  container.settings: programs are given their passwords here
  container.command: a password is sometimes given here too
  container.labels: anybody may write anything on one. The label that says which instance it is, is shown as instance
  container.files: where its files are kept on the computer, which can name people and projects
  container.rest: it isn't needed, and Docker adds more to it with each version
```

The tests take everything Docker said about the three containers and the computer, and change each thing in turn. Only the things on the lens's list make any difference to what gets out.

## Using it

Two people have to agree to the lenses before anything is shown: whoever owns them, and whoever runs the computer. They only have to do it once for each computer, and it covers every container that ever runs there.

```bash
framework/docker-reader/read-docker lenses
```

```bash
framework/docker-reader/read-docker agree office-mac --as owner --by Priya
```

```bash
framework/docker-reader/read-docker agree office-mac --as computer --by Sam
```

```bash
framework/docker-reader/read-docker look office-mac
```

- **`office-mac` is what you call the computer.** It has to be told, because Docker's own name for it may be the same on every computer. If two are given one name by mistake, the inventory notices.
- **It shows everything on the computer,** including what has nothing to do with us.
- **A report soon gets old.** After ten minutes the inventory no longer takes it for the present. `--every 60` looks once a minute, until you stop it.

## Telling the inventory

`look` writes a file to `.run/docker-reader/reports`. An inventory that is given that folder reads it (the service's setting is `amorphic.inventory.platforms`). Its catalogue has to say what a Docker network is:

```yaml
- entry: pkg:definition/place.docker.network@1.0
  place:
    description: A network that Docker made. Those on it can reach each other.
    inside: { computer: place.computer }
    close: false
```

A network says who can talk to whom. It doesn't say who something belongs to.

## Where to look

| | |
|---|---|
| `Docker` | The six questions it asks, and nothing else |
| `Sorted` | Puts the answers in an order that a lens can be written for |
| [`docker-computer.yaml`](src/main/resources/dev/amorphic/docker/docker-computer.yaml), [`docker-container.yaml`](src/main/resources/dev/amorphic/docker/docker-container.yaml) | The two lenses |
| `Proof` | What shows that they can be trusted, for whoever is asked to agree |
| `Reader` | Makes the report, only from what the lenses show |
| [`ReadmeTest`](src/test/java/dev/amorphic/docker/ReadmeTest.java) | The examples above, checked each time the tests run, with answers recorded from Docker |

- **Next:** [the inventory](../inventory-core/README.md), which joins this to what we know
