package org.w3c.xq30;

import static org.w3c.xq30.XParserTreeConstants.*;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import java.util.Set;

import javax.xml.transform.Source;
import javax.xml.transform.TransformerException;
import javax.xml.transform.URIResolver;
import javax.xml.transform.stream.StreamSource;

/**
 * Validates an XQuery file by:
 * <ol>
 * <li>Parsing the entry file via the configured {@link URIResolver}</li>
 * <li>Resolving and parsing all transitively imported modules</li>
 * <li>Running {@link XParseTree#resolve} to detect undeclared variables and
 * unresolved function calls</li>
 * </ol>
 *
 * <h3>Module resolution</h3>
 * The pluggable {@link URIResolver} (see {@link #getResolver()}) handles all
 * module loading. The built-in {@link FileSystemURIResolver} applies the
 * following rules:
 * <ul>
 * <li>If the {@code at} URI starts with {@code /}: resolved relative to the
 * configured <em>module root</em> directory (the leading {@code /} is
 * stripped).</li>
 * <li>Otherwise: resolved relative to the {@code systemId} of the importing
 * module.</li>
 * </ul>
 * If the resolver returns {@code null} the import is silently skipped (the
 * imported namespace prefix should appear in the catalog so that its function
 * calls do not surface as warnings).
 */
public class XQueryValidator {

    private final URIResolver resolver;

    /**
     * Create a validator backed by the given resolver.
     *
     * @param resolver handles all module URI resolution and content loading
     */
    public XQueryValidator(URIResolver resolver) {
        this.resolver = resolver;
    }

    /** Returns the resolver used by this validator. */
    public URIResolver getResolver() {
        return resolver;
    }

    // =========================================================================
    // Main entry points
    // =========================================================================

    /**
     * Validate starting from the given entry URI.
     *
     * <p>
     * The entry URI is passed to the resolver with an empty base URI. For
     * the default {@link FileSystemURIResolver} this can be an absolute path
     * string such as {@code "/home/user/project/main.xqy"}.
     *
     * @param entryUri    logical URI of the file to validate (passed as
     *                    {@code href}
     *                    to the resolver with an empty base)
     * @param catalogFile optional extra {@code prefix=uri} properties file for
     *                    additional known namespaces; may be {@code null}
     * @return list of diagnostics (errors and warnings); empty list ⟹ clean
     */
    public List<XQueryError> validate(String entryUri, Path catalogFile) {
        XParseTree tree = new XParseTree();
        if (catalogFile != null && Files.exists(catalogFile)) {
            tree.loadCatalog(catalogFile);
        }

        // Load built-in function signatures from catalog XQY resources on the
        // classpath.
        // This must happen before user modules are processed so catalog functions
        // are available for arity checking during resolve().
        tree.loadCatalogResources();

        Set<String> visited = new LinkedHashSet<>();
        Queue<Work> work = new LinkedList<>();
        // Seed: entry file with empty base
        work.add(new Work(entryUri, ""));

        List<XQueryError> parseErrors = new ArrayList<>();

        while (!work.isEmpty()) {
            Work w = work.poll();

            // Resolve URI → Source
            Source source;
            try {
                source = resolver.resolve(w.href, w.base);
            } catch (TransformerException e) {
                parseErrors.add(new XQueryError(w.href, 0, 0,
                        XQueryError.Severity.ERROR,
                        "cannot resolve module '" + w.href + "': " + e.getMessage()));
                continue;
            }
            if (source == null) {
                if (w.href.equals(entryUri))
                    throw new RuntimeException("Cannot resolve entry module '" + w.href + "'");
                // Module source not found. If the namespace is covered by the catalog
                // (built-in or user-supplied), assume the catalog defines its symbols
                // and continue silently. Otherwise emit an error.
                if (!tree.hasKnownNamespaceUri(w.nsUri)) {
                    parseErrors.add(new XQueryError(w.base.isEmpty() ? w.href : w.base, 0, 0,
                            XQueryError.Severity.ERROR,
                            "cannot find imported module '" + w.href
                                    + "'" + (w.nsUri != null && !w.nsUri.isEmpty()
                                            ? " (namespace " + w.nsUri + ")"
                                            : "")));
                }
                continue;
            }

            // Use systemId as the canonical module name (for de-dup and diagnostics)
            String moduleName = source.getSystemId() != null ? source.getSystemId() : w.href;
            if (!visited.add(moduleName))
                continue;

            // Read content
            String content;
            try {
                content = readSource(source);
            } catch (IOException e) {
                parseErrors.add(new XQueryError(moduleName, 0, 0,
                        XQueryError.Severity.ERROR, "cannot read module: " + e.getMessage()));
                continue;
            }

            // Parse into shared tree
            SimpleNode module;
            try {
                module = tree.parseModuleInto(moduleName, content);
            } catch (ParseException e) {
                String msg = e.currentToken != null
                        ? e.getMessage() + " at line " + e.currentToken.beginLine
                                + ", column " + e.currentToken.beginColumn
                        : e.getMessage();
                parseErrors.add(new XQueryError(moduleName, 0, 0,
                        XQueryError.Severity.ERROR, "parse error: " + msg));
                continue;
            }

            // Enqueue discovered imports
            for (Work imp : extractImports(module, moduleName)) {
                work.add(imp);
            }
        }

        List<XQueryError> errors = new ArrayList<>(parseErrors);
        errors.addAll(tree.resolve(tree.getRootNode()));
        return errors;
    }

    // =========================================================================
    // Convenience static factory (preserves the original Main.java API)
    // =========================================================================

    /**
     * Validate a file on the filesystem.
     *
     * <p>
     * Equivalent to:
     * 
     * <pre>
     * new XQueryValidator(new FileSystemURIResolver(moduleRoot))
     *         .validate(entryFile.toAbsolutePath().toString(), catalogFile)
     * </pre>
     *
     * @param entryFile   file to validate
     * @param moduleRoot  root against which absolute {@code at} URIs are resolved
     * @param catalogFile optional extra catalog; may be {@code null}
     */
    public static List<XQueryError> validate(Path entryFile, Path moduleRoot,
            Path catalogFile) {
        return new XQueryValidator(new FileSystemURIResolver(moduleRoot))
                .validate(entryFile.toAbsolutePath().normalize().toString(), catalogFile);
    }

    // =========================================================================
    // FileSystemURIResolver
    // =========================================================================

    /**
     * Default {@link URIResolver} that loads modules from the filesystem.
     *
     * <ul>
     * <li>{@code href} starts with {@code /}: resolved against {@code moduleRoot}
     * (the leading slash is stripped)</li>
     * <li>Otherwise: resolved relative to the directory portion of {@code base}.
     * If {@code base} is empty the href is treated as an absolute path.</li>
     * </ul>
     * Returns {@code null} when the resolved file does not exist.
     */
    public static class FileSystemURIResolver implements URIResolver {

        private final Path moduleRoot;

        public FileSystemURIResolver(Path moduleRoot) {
            this.moduleRoot = moduleRoot.toAbsolutePath();
        }

        @Override
        public Source resolve(String href, String base) throws TransformerException {
            Path resolved;
            if (base != null && !base.isEmpty()) {
                // Resolving an import: href came from an "at" clause
                if (href.startsWith("/")) {
                    // Leading slash means relative to the module root (MarkLogic convention)
                    resolved = moduleRoot.resolve(href.substring(1));
                } else {
                    // Relative to the importing file's directory
                    Path baseDir = Path.of(base).getParent();
                    resolved = (baseDir != null) ? baseDir.resolve(href) : Path.of(href);
                }
            } else {
                // Entry file (base is empty): href is always an absolute OS path
                resolved = Path.of(href);
            }
            resolved = resolved.toAbsolutePath().normalize();
            if (!Files.exists(resolved))
                return null;
            StreamSource ss = new StreamSource(resolved.toFile());
            ss.setSystemId(resolved.toString());
            return ss;
        }
    }

    // =========================================================================
    // Internal helpers
    // =========================================================================

    private record Work(String href, String base, String nsUri) {
        /** Convenience constructor for the entry file (no import metadata). */
        Work(String href, String base) {
            this(href, base, null);
        }
    }

    /**
     * Read the content of a {@link Source}. Priority:
     * Reader > InputStream > systemId (file path).
     */
    private static String readSource(Source source) throws IOException {
        if (source instanceof StreamSource ss) {
            Reader r = ss.getReader();
            if (r != null)
                return readAll(r);
            if (ss.getInputStream() != null)
                return readAll(new InputStreamReader(ss.getInputStream()));
            if (ss.getSystemId() != null)
                return Files.readString(Path.of(ss.getSystemId()));
        }
        throw new IOException("Cannot read source: " + source.getSystemId());
    }

    private static String readAll(Reader r) throws IOException {
        try (BufferedReader br = new BufferedReader(r)) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null)
                sb.append(line).append('\n');
            return sb.toString();
        }
    }

    /**
     * Walk the given module AST and collect all {@code import module} declarations,
     * returning one {@link Work} item per {@code at} URI. Each item carries the at-URI,
     * the importing module's systemId as base, and the imported namespace URI.
     */
    static List<Work> extractImports(SimpleNode module, String importingModuleName) {
        List<Work> result = new ArrayList<>();
        collectImports(module, importingModuleName, result);
        return result;
    }

    /** Keep the old name for backwards-compat with tests. */
    static List<String> extractAtUris(SimpleNode module) {
        List<Work> imports = new ArrayList<>();
        collectImports(module, "", imports);
        List<String> result = new ArrayList<>();
        for (Work w : imports) result.add(w.href());
        return result;
    }

    private static void collectImports(SimpleNode node, String base, List<Work> result) {
        if (node == null)
            return;
        if (node.getId() == JJTMODULEIMPORT) {
            String nsUri = null;
            int uriCount = 0;
            for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                SimpleNode child = node.getChild(i);
                if (child.getId() == JJTURILITERAL) {
                    uriCount++;
                    SimpleNode str = child.jjtGetNumChildren() > 0 ? child.getChild(0) : null;
                    String raw = str != null ? str.getValue() : child.getValue();
                    String val = (raw != null && raw.length() >= 2)
                            ? raw.substring(1, raw.length() - 1) : null;
                    if (uriCount == 1) {
                        nsUri = val; // first URILiteral = namespace URI
                    } else if (val != null) {
                        result.add(new Work(val, base, nsUri)); // subsequent = at-URIs
                    }
                }
            }
        }
        for (int i = 0; i < node.jjtGetNumChildren(); i++) {
            collectImports(node.getChild(i), base, result);
        }
    }

    /**
     * Convenience {@link URIResolver} backed by an in-memory map.
     * Useful for unit tests.
     *
     * <p>
     * Resolution: the {@code href} is used directly as a map key. If
     * {@code href} ends with a path segment (everything after the last {@code /})
     * and the full href is not found, the bare filename is also tried so that
     * relative imports from nested directories work with flat maps.
     */
    public static class InMemoryURIResolver implements URIResolver {

        private final java.util.Map<String, String> modules;

        public InMemoryURIResolver(java.util.Map<String, String> modules) {
            this.modules = modules;
        }

        @Override
        public Source resolve(String href, String base) {
            String content = modules.get(href);
            if (content == null) {
                // Try bare filename for relative imports like "lib/util.xqy" → "util.xqy"
                int slash = href.lastIndexOf('/');
                if (slash >= 0)
                    content = modules.get(href.substring(slash + 1));
            }
            if (content == null)
                return null;
            StreamSource ss = new StreamSource(new StringReader(content));
            ss.setSystemId(href);
            return ss;
        }
    }
}
