# RAML validation tooling

`validate-raml.js` validates `src/main/resources/api/inventory-api.raml` with the open-source
`raml-1-parser` (Apache-2.0). See [the RAML README](../../src/main/resources/api/README.md).

```bash
npm install
npm run validate                       # or: node validate-raml.js path/to/api.raml
```

`node_modules/` is git-ignored. Only `package.json` and the script are part of the repository.
