package org.w3c.xq30;

import static org.w3c.xq30.XParserTreeConstants.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import java.util.Set;

/**
 * Validates an XQuery file by:
 * <ol>
 *   <li>Parsing the entry file</li>
 *   <li>Resolving and parsing all transitively imported modules</li>
 *   <li>Running {@link XParseTree#resolve} to detect undeclared variables and
 *       unresolved function calls</li>
 * </ol>
 *
 * <h3>Module resolution</h3>
 * <ul>
 *   <li>If the {@code at} URI starts with {@code /}: resolved relative to the
 *       <em>module root</em> directory (the leading {@code /} is stripped).</li>
 *   <li>Otherwise: resolved relative to the directory containing the importing
 *       file.</li>
 * </ul>
 * If a resolved path does not exist on disk the import is silently skipped
 * (the imported namespace prefix must then appear in the catalog so that calls
 * to its functions do not surface as warnings).
 */
public class XQueryValidator {

    private XQueryValidator() {}

    /**
     * Validate a single XQuery file.
     *
     * @param entryFile  the file to validate
     * @param moduleRoot the root directory against which absolute {@code at} URIs
     *                   are resolved
     * @param catalogFile optional extra catalog properties file; may be {@code null}
     * @return list of diagnostics (errors and warnings); empty ⟹ clean
     */
    public static List<XQueryError> validate(Path entryFile, Path moduleRoot,
            Path catalogFile) {

        XParseTree tree = new XParseTree();

        // Load extra catalog entries if provided
        if (catalogFile != null && Files.exists(catalogFile)) {
            tree.loadCatalog(catalogFile);
        }

        Set<String> visited = new LinkedHashSet<>();
        Queue<ParseWork> work = new LinkedList<>();
        work.add(new ParseWork(entryFile.toAbsolutePath().normalize(), entryFile));

        List<XQueryError> parseErrors = new ArrayList<>();

        while (!work.isEmpty()) {
            ParseWork pw = work.poll();
            Path file = pw.file;
            String canonical = file.toString();
            if (!visited.add(canonical)) continue;
            if (!Files.exists(file)) continue;

            // Module name = path relative to moduleRoot (for diagnostics)
            String moduleName;
            try {
                moduleName = moduleRoot.toAbsolutePath().relativize(file.toAbsolutePath()).toString();
            } catch (IllegalArgumentException e) {
                moduleName = file.toString();
            }

            SimpleNode module;
            try {
                String content = Files.readString(file);
                module = tree.parseModuleInto(moduleName, content);
            } catch (ParseException e) {
                String msg = e.currentToken != null
                        ? e.getMessage() + " at line " + e.currentToken.beginLine
                                + ", column " + e.currentToken.beginColumn
                        : e.getMessage();
                parseErrors.add(new XQueryError(moduleName, 0, 0,
                        XQueryError.Severity.ERROR, "parse error: " + msg));
                continue;
            } catch (IOException e) {
                parseErrors.add(new XQueryError(moduleName, 0, 0,
                        XQueryError.Severity.ERROR, "cannot read file: " + e.getMessage()));
                continue;
            }

            // Discover imports in the freshly-parsed module
            for (AtImport imp : extractImports(module)) {
                Path resolved = resolveAtUri(imp.atUri, file, moduleRoot);
                if (resolved != null && Files.exists(resolved)) {
                    work.add(new ParseWork(resolved.normalize(), file));
                }
                // If unresolvable, leave it to the catalog to suppress warnings
            }
        }

        List<XQueryError> errors = new ArrayList<>(parseErrors);
        errors.addAll(tree.resolve(tree.getRootNode()));
        return errors;
    }

    // -------------------------------------------------------------------------
    // Internal helpers
    // -------------------------------------------------------------------------

    private record ParseWork(Path file, Path importingFile) {}

    private record AtImport(String atUri) {}

    /**
     * Walk the top-level prolog of {@code module} and collect all
     * {@code import module … at "…"} at-URIs.
     */
    private static List<AtImport> extractImports(SimpleNode module) {
        List<AtImport> result = new ArrayList<>();
        collectImports(module, result);
        return result;
    }

    private static void collectImports(SimpleNode node, List<AtImport> result) {
        if (node == null) return;
        if (node.getId() == JJTMODULEIMPORT) {
            // Children: [NCName?, URILiteral(namespace), URILiteral(at-1)?, ...]
            // at-URIs are the 2nd and subsequent URILiteral children
            int uriCount = 0;
            for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                SimpleNode child = node.getChild(i);
                if (child.getId() == JJTURILITERAL) {
                    uriCount++;
                    if (uriCount >= 2) {
                        // This is an at-URI
                        SimpleNode str = child.jjtGetNumChildren() > 0
                                ? child.getChild(0) : null;
                        String raw = str != null ? str.getValue()
                                : (child.getValue() != null ? child.getValue() : null);
                        if (raw != null && raw.length() >= 2) {
                            // Strip surrounding quotes
                            String uri = raw.substring(1, raw.length() - 1);
                            result.add(new AtImport(uri));
                        }
                    }
                }
            }
        }
        for (int i = 0; i < node.jjtGetNumChildren(); i++) {
            collectImports(node.getChild(i), result);
        }
    }

    /**
     * Resolve an at-URI:
     * <ul>
     *   <li>Starts with {@code /}: relative to {@code moduleRoot}
     *       (leading slash stripped)</li>
     *   <li>Otherwise: relative to the directory of the importing file</li>
     * </ul>
     */
    private static Path resolveAtUri(String atUri, Path importingFile, Path moduleRoot) {
        if (atUri == null || atUri.isEmpty()) return null;
        if (atUri.startsWith("/")) {
            return moduleRoot.resolve(atUri.substring(1));
        } else {
            Path parent = importingFile.getParent();
            return parent != null ? parent.resolve(atUri) : Path.of(atUri);
        }
    }
}
