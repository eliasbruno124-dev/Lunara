# Lunara maintenance

- Read `docs/CODE_GUIDE.md`. Search `docs/CODE_MAP.md` (large, generated) to
  locate the relevant implementation instead of reading it whole. The map is a
  syntax inventory, not a runtime call graph.
- After changing repository source or documentation, run `npm run code-map:write`
  and then `npm run code-map:check`. Do not edit generated maps manually. When a
  flow changes, review its description in `docs/code-map-flows.json`; the check
  verifies references, not prose.
- Preserve identity isolation, encrypted local data, queued changes and explicit
  revocation. Use synthetic data for tests and screenshots.
- Deployment credentials, signing keys and production data never belong in this
  repository or its generated documentation.
