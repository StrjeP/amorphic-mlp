# access: one way to call anything

Spec: `docs/specs/02-envelope-and-uniform-access.md`. What is sent is an envelope, `../envelope`.

- `:access` (`amorphic-systems/access`) has `Invoker.invoke(address, envelope) -> Reply` (reply plus `Timing`) and three bindings: `LocalBinding` (a `Handler`), `RemoteBinding` (`POST {url}/invoke`) and `AdapterBinding` (maps the primary aspect onto a plain GET and back; times the service).
- The catalogue says how each remote version is reached (`access: { via: envelope }` or an adapter) and lists schemas (`demos/pricing/run/schemas/`); `Catalogue.schema` resolves them.
