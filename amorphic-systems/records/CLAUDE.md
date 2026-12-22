# records: JSON lines on disk

Who approved what is `../approval`, which is kept through this.

- Records and approvals (`docs/history/shared-governor-plan.md`, slices 0 to 6 built, so finished; each demo's plan says where its governor lives): `:records` (`amorphic-systems/records`) has `JsonLines<T>`, a record kept as JSON lines (appended, read back on opening; a line that can't be read stops it, naming the file and line; `append` for a file several processes write).
- The agent, capacity and forced change demos keep their records through it; the framework's own logs don't yet.
