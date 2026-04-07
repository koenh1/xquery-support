# xquery-support

A Java 17 toolchain for MarkLogic-flavoured XQuery and XSLT:

- **Parser** — full XQuery 3.0 + MarkLogic extensions (update, `xdmp:*`, etc.), generated from a grammar spec via JavaCC
- **Formatter** — idempotent pretty-printer for XQuery and XSLT
- **Validator** — cross-module variable and function-call checker
- **Dependency analyser** — import tree explorer with cycle detection
- **LSP server** — Language Server Protocol back-end consumed by the bundled VS Code extension

---

## Requirements

- Java 17 (build and runtime)
- Gradle wrapper (`./gradlew`) — no separate Gradle install needed

---

## Building

```sh
./gradlew shadowJar
```

Produces `build/libs/xquery-support-all.jar` — a self-contained fat JAR.

### Build pipeline

The parser is generated, not hand-written:

1. `xpath-grammar.xml` (W3C grammar spec + MarkLogic extensions)
2. → `strip.xsl` (XSLT) — extract the chosen grammar subsets
3. → `jjtree.xsl` / `javacc.xsl` (XSLT via Saxon) — emit a JJTree `.jjt` file
4. → JJTree → JavaCC — generate the parser Java sources
5. → `overlayHandWritten` — replace the JJTree-generated `SimpleNode.java` with the hand-written version

Grammar subsets are selected by Gradle properties:

```sh
./gradlew shadowJar -Pspec1=xquery30 -Pspec2=update -Pspec3=dummy
```

---

## Running tests

```sh
./gradlew test
```

---

## CLI reference

All commands are invoked via the fat JAR:

```sh
java -jar build/libs/xquery-support-all.jar <command> [options] <file>
```

### `--format` — Pretty-print a file

```sh
java -jar xquery-support-all.jar --format [--verify] [--skip-comments] <file>
```

| Option | Description |
|---|---|
| `--verify` | Re-parse the formatted output and assert AST equivalence |
| `--skip-comments` | Strip comments from the output |

Supported file types: `.xqy`, `.xq`, `.xqm`, `.xql`, `.xquery`, `.xsl`, `.xslt`, `.xml`.

Output goes to stdout.

---

### `--validate` — Validate variable and function references

```sh
java -jar xquery-support-all.jar --validate [--root <dir>] [--catalog <file>] [--recursive] <file>
```

Resolves and parses all transitively imported modules, then checks:
- Undeclared variables
- Calls to unknown or wrong-arity functions

| Option | Description |
|---|---|
| `--root <dir>` | Module root for resolving absolute `at` URIs (e.g. `/lib/utils.xqy` → `<root>/lib/utils.xqy`). Auto-detected from the entry file's imports when omitted. |
| `--catalog <file>` | Extra `prefix=uri` properties file for additional known namespaces |
| `--recursive` | Also report diagnostics from imported modules (default: entry file only) |

Exits with code `1` if any errors are found.

#### Built-in function catalog

The validator ships with function signatures for all standard MarkLogic namespaces. Imports whose namespace URI is in the catalog are treated as resolved even if the file is not on disk.

| Prefix | Namespace |
|---|---|
| `fn` | `http://www.w3.org/2005/xpath-functions` |
| `xs` | `http://www.w3.org/2001/XMLSchema` |
| `xdmp` | `http://marklogic.com/xdmp` |
| `cts` | `http://marklogic.com/cts` |
| `sem` | `http://marklogic.com/semantics` |
| `search` | `http://marklogic.com/appservices/search` |
| `json` | `http://marklogic.com/xdmp/json` |
| `map` | `http://marklogic.com/xdmp/map` |
| `math` | `http://marklogic.com/xdmp/math` |
| `geo` | `http://marklogic.com/geospatial` |
| `functx` | `http://www.functx.com` |
| `sc`, `temporal`, `sql`, `rdf`, `ooxml`, `dbg`, `prof` | various MarkLogic built-ins |

Additional namespace-to-URI mappings live in
`src/main/resources/org/w3c/xq30/default-namespaces.properties`.

#### Optional parameters in catalog signatures

The catalog syntax uses `[...]` to mark optional parameters:

```xquery
declare function xdmp:document-get($uri as xs:string, [$options as node()?]) as document-node()? external;
```

A trailing `$_` marks a variadic (any number of extra arguments) function:

```xquery
declare function xdmp:apply($fn as xdmp:function, $_) as item()* external;
```

---

### `--deps` — Show the import dependency tree

```sh
java -jar xquery-support-all.jar --deps [--root <dir>] [--dot] <file>
```

| Option | Description |
|---|---|
| `--root <dir>` | Module root (same semantics as `--validate`) |
| `--dot` | Emit Graphviz DOT instead of an ASCII tree |

#### ASCII tree output (default)

```
etl/main.xqy
├── lib/xquery/commons/utils.xqy
│   └── /MarkLogic/semantics.xqy  [catalog]
├── lib/connect/enrichment/main.xqy
│   ├── lib/connect/import/compare-enrichment.xqy
│   │   └── lib/connect/enrichment/main.xqy  [circular]
│   └── /MarkLogic/appservices/search/search.xqy  [catalog]
└── lib/xquery/etl/cdc.xqy
    └── /schemas/tr/xhtml5-ml-restricted.xqy  [not found]
```

| Tag | Meaning |
|---|---|
| *(none)* | Module found on disk, fully expanded below |
| `[already shown]` | Module already expanded earlier in the tree |
| `[circular]` | Import would create a cycle — code smell |
| `[catalog]` | File not on disk, but namespace covered by the built-in catalog |
| `[not found]` | File not on disk and namespace unknown |

#### DOT output (`--dot`)

Pipe into Graphviz to render a graph:

```sh
java -jar xquery-support-all.jar --deps --root src/ --dot entry.xqy \
  | dot -Tsvg -o deps.svg
```

Node/edge styling:

| Element | Style | Meaning |
|---|---|---|
| Entry node | Filled blue box | The file you passed in |
| Regular module | Plain box | Resolved on disk |
| Catalog module | Gray dashed ellipse | Covered by built-in catalog |
| Missing module | Orange dashed ellipse | Not found |
| Circular edge | Red dashed arrow | Import cycle |

---

### `--lsp` — Start the LSP language server

```sh
java -jar xquery-support-all.jar --lsp
```

Communicates over stdin/stdout using the Language Server Protocol.
Normally started automatically by the VS Code extension.

---

### Parse mode (default)

```sh
java -jar xquery-support-all.jar [options] <file> [<file> ...]
```

| Option | Description |
|---|---|
| `-xml` | Emit an XML representation of the AST |
| `-verbose` | Print the AST tree |
| `-continue-on-error` | Continue to next file after a parse error (default: exit) |

---

## VS Code extension

The `vscode-extension/` directory contains a TypeScript extension that:
- Registers `.xqy`, `.xq`, `.xqm`, `.xql`, `.xquery` as the `xquery` language
- Starts `xquery-support-all.jar --lsp` as a language server
- Provides formatting (`Format Document`) via the LSP `textDocument/formatting` request

### Building the extension

```sh
cd vscode-extension
npm install
npm run compile
```

### Settings

| Setting | Default | Description |
|---|---|---|
| `xqueryFormatter.javaPath` | `java` | Path to the Java executable |
| `xqueryFormatter.serverJar` | *(bundled)* | Path to `xquery-support-all.jar`; uses the bundled JAR when empty |

---

## Project layout

```
xquery-support/
├── src/
│   ├── main/
│   │   ├── java/org/w3c/xq30/
│   │   │   ├── Main.java                 # CLI entry point
│   │   │   ├── XParseTree.java           # Semantic analysis (scoping, resolution)
│   │   │   ├── XQueryValidator.java      # Cross-module validation orchestrator
│   │   │   ├── XQueryError.java          # Diagnostic record
│   │   │   ├── SimpleNode.java           # AST node (overrides JJTree default)
│   │   │   ├── Xq2xml.java               # AST → XML serialiser
│   │   │   ├── format/                   # XQuery and XSLT formatters
│   │   │   └── lsp/                      # LSP server implementation
│   │   ├── resources/
│   │   │   ├── catalog/                  # Built-in function signatures (*.xqy)
│   │   │   └── org/w3c/xq30/
│   │   │       └── default-namespaces.properties
│   │   └── xsl/                          # XSLT grammar transformation pipeline
│   └── test/java/xquery/                 # JUnit 4 test suite
├── test/marklogic-ext/                   # Real-world test corpus
├── vscode-extension/                     # VS Code extension (TypeScript)
├── xpath-grammar.xml                     # Grammar specification
├── build.gradle                          # Gradle build
└── gradlew                               # Gradle wrapper
```

---

## License

See `LICENSE` file (if present); otherwise all rights reserved.
