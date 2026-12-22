# envelope: the shape of a request and a reply

Spec: `docs/specs/02-envelope-and-uniform-access.md`. Sending one is `../access`.

- `:envelope` (`amorphic-systems/envelope`) is a header (`id`, `purpose` = the envelope's own spec, `pkg:envelope/request@1.0` or `reply@1.0`) plus named aspects, each with a `schema` address and a `body`; requests and replies need `primary` (the primary aspect: what is asked, or the result or error) and `causation`; a failure is a reply under `pkg:schema/error@1.0`.
- `EnvelopeJson` is the wire form; built-in schemas ship in the jar (`Schemas`).
