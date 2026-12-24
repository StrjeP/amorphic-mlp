# access: one way to call anything

Spec: `docs/specs/02-envelope-and-uniform-access.md`. What is sent is an envelope, `../envelope`.

- `:access` (`framework/access`) has `Invoker.invoke(address, envelope) -> Reply` (reply plus `Timing`) and three bindings: `LocalBinding` (a `Handler`), `RemoteBinding` (`POST {url}/invoke`) and `AdapterBinding` (maps the primary aspect onto a plain GET and back; times the service).
- `Starter` is how a module written in Java is started with its settings, by any program (spec 05, section 51; `../front`). It is here so that a module depends on nothing more than this. `Starters` finds one by the name the catalogue has, and starts it.
- The catalogue says how each remote version is reached (`access: { via: envelope }` or an adapter) and lists schemas (`demos/pricing/run/schemas/`); `Catalogue.schema` resolves them.
