# topology: who actually answered

Spec: `docs/specs/03-topology.md`. The handshake as the pricing app uses it is in `amorphic-demo-app/CLAUDE.md`.

- `:topology` (`amorphic-systems/topology`) has `Topology` (caller plus roles, each with its step, role and the instance that answered; no generation), addressed `pkg:topology/<outcome>?hash=<sha-256>` (for example `pkg:topology/quote`), `CallRecord` (envelope id, `causedBy`, generation, topology) and `TopologyLog` (append-only JSON lines, read back on start).
