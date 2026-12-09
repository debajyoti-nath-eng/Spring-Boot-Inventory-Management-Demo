/*
 * Validates the RAML 1.0 API specification with raml-1-parser (the open-source RAML reference parser,
 * Apache-2.0). It parses the root file and every !include, expands traits and resource types, checks
 * types, and validates every example against its type.
 *
 *   cd tools/raml
 *   npm install
 *   npm run validate            (or: node validate-raml.js path/to/other.raml)
 *
 * Exit code 0 = valid, 1 = errors found. Warnings are printed but do not fail the run.
 */
'use strict';
const path = require('path');
const raml = require('raml-1-parser');

const file = path.resolve(process.argv[2] ||
    path.join(__dirname, '..', '..', 'src', 'main', 'resources', 'api', 'inventory-api.raml'));

const api = raml.loadApiSync(file, { rejectOnErrors: false });
const issues = api.errors();
const errors = issues.filter(e => !e.isWarning);
const warnings = issues.filter(e => e.isWarning);

for (const e of issues) {
    const where = `${path.relative(process.cwd(), e.path || file)}:${(e.range && e.range.start.line + 1) || '?'}`;
    console.log(`${e.isWarning ? 'WARNING' : 'ERROR  '} ${where}  ${e.message}`);
}

// Summary: every resource with its methods, after traits and resource types were applied.
const expanded = api.expand ? api.expand() : api;
let methods = 0;
const walk = (resources) => resources.forEach(r => {
    const ms = r.methods().map(m => m.method().toUpperCase());
    methods += ms.length;
    if (ms.length) console.log(`  ${ms.join(',').padEnd(24)} ${r.completeRelativeUri()}`);
    walk(r.resources());
});
console.log(`\n${expanded.title()} ${expanded.version()} - resources:`);
walk(expanded.resources());
console.log(`\n${methods} methods, ${expanded.types().length} types, ${errors.length} error(s), ${warnings.length} warning(s)`);
process.exit(errors.length ? 1 : 0);
