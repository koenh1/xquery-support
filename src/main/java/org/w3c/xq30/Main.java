package org.w3c.xq30;

import org.w3c.xq30.format.XQueryFormatter;
import org.w3c.xq30.format.XsltFormatter;
import org.w3c.xq30.lsp.ServerLauncher;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Main entry point with CLI switches.
 * <ul>
 * <li>{@code --lsp} — Start the LSP language server (stdin/stdout)</li>
 * <li>{@code --format <file>} — Format a file and print to stdout</li>
 * <li>{@code [options] <paths...>} — Parse XQuery files</li>
 * <li>{@code --help} — Show usage</li>
 * </ul>
 *
 * Parse options:
 * <ul>
 * <li>{@code -xml} — Output XML representation of parsed files</li>
 * <li>{@code -verbose} — Output the AST tree for parsed files</li>
 * <li>{@code -continue-on-error} — Continue parsing remaining files after an
 * error</li>
 * </ul>
 * Default parse behavior: print file name and any error, exit on first error.
 */
public class Main {

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            printHelp();
            return;
        }

        switch (args[0]) {
            case "--lsp":
                ServerLauncher.main(args);
                return;

            case "--format":
                if (args.length < 2) {
                    System.err.println("Usage: --format [--verify] [--skip-comments] <file>");
                    System.exit(1);
                }
                boolean verify = false;
                boolean skipComments = false;
                String formatFilePath = null;
                for (int i = 1; i < args.length; i++) {
                    if (args[i].equals("--verify")) {
                        verify = true;
                    } else if (args[i].equals("--skip-comments")) {
                        skipComments = true;
                    } else {
                        formatFilePath = args[i];
                    }
                }
                if (formatFilePath == null) {
                    System.err.println("Usage: --format [--verify] [--skip-comments] <file>");
                    System.exit(1);
                }
                formatFile(formatFilePath, verify, skipComments);
                return;

            case "--validate":
                if (args.length < 2) {
                    System.err.println("Usage: --validate [--root <dir>] [--catalog <file>] [--recursive] <file>");
                    System.exit(1);
                }
                Path validateRoot = null; // null = auto-detect
                Path catalogFile = null;
                String validateFilePath = null;
                boolean recursive = false;
                for (int i = 1; i < args.length; i++) {
                    switch (args[i]) {
                        case "--root":
                            if (++i < args.length) validateRoot = Path.of(args[i]);
                            break;
                        case "--catalog":
                            if (++i < args.length) catalogFile = Path.of(args[i]);
                            break;
                        case "--recursive":
                            recursive = true;
                            break;
                        default:
                            validateFilePath = args[i];
                    }
                }
                if (validateFilePath == null) {
                    System.err.println("Usage: --validate [--root <dir>] [--catalog <file>] [--recursive] <file>");
                    System.exit(1);
                }
                validateFile(validateFilePath, validateRoot, catalogFile, recursive);
                return;

            case "--deps":
                if (args.length < 2) {
                    System.err.println("Usage: --deps [--root <dir>] <file>");
                    System.exit(1);
                }
                Path depsRoot = null;
                String depsFilePath = null;
                for (int i = 1; i < args.length; i++) {
                    if (args[i].equals("--root")) {
                        if (++i < args.length) depsRoot = Path.of(args[i]);
                    } else {
                        depsFilePath = args[i];
                    }
                }
                if (depsFilePath == null) {
                    System.err.println("Usage: --deps [--root <dir>] <file>");
                    System.exit(1);
                }
                depsTree(depsFilePath, depsRoot);
                return;

            case "--help":
                printHelp();
                return;
        }

        // Parse mode: collect options and paths
        boolean xmlOutput = false;
        boolean verbose = false;
        boolean continueOnError = false;
        List<String> paths = new ArrayList<>();

        for (String arg : args) {
            switch (arg) {
                case "-xml":
                    xmlOutput = true;
                    break;
                case "-verbose":
                    verbose = true;
                    break;
                case "-continue-on-error":
                    continueOnError = true;
                    break;
                default:
                    paths.add(arg);
                    break;
            }
        }

        if (paths.isEmpty()) {
            System.err.println("Error: no files or directories specified");
            System.exit(1);
        }

        int errorCount = parsePaths(paths, xmlOutput, verbose, continueOnError);
        if (errorCount > 0) {
            System.exit(1);
        }
    }

    /**
     * Parse all given paths (files/directories).
     * Returns the number of errors encountered.
     */
    private static int parsePaths(List<String> paths, boolean xmlOutput,
            boolean verbose, boolean continueOnError) {
        XParseTree p = new XParseTree();
        int errorCount = 0;

        for (String pathStr : paths) {
            File root = new File(pathStr);
            List<File> files = collectXQueryFiles(root);
            for (File file : files) {
                String relativePath = root.isDirectory()
                        ? root.toURI().relativize(file.toURI()).getPath()
                        : file.getName();
                try {
                    Node module = p.parseModule(relativePath,
                            Files.readString(file.toPath()));

                    System.out.println(relativePath);

                    if (verbose) {
                        ((SimpleNode) module).dump("  ");
                    }

                    if (xmlOutput) {
                        StringWriter sw = new StringWriter();
                        Xq2xml.convert("", new PrintWriter(sw), (SimpleNode) module);
                        System.out.println(sw);
                    }
                } catch (ParseException ex) {
                    errorCount++;
                    if (ex.currentToken != null) {
                        System.err.println("ERROR: " + relativePath + ":"
                                + ex.currentToken.beginLine + ":"
                                + ex.currentToken.beginColumn + " "
                                + ex.getMessage());
                    } else {
                        System.err.println("ERROR: " + relativePath + ": "
                                + ex.getMessage());
                    }
                    if (!continueOnError) {
                        return errorCount;
                    }
                } catch (Exception ex) {
                    errorCount++;
                    System.err.println("ERROR: " + relativePath + ": " + ex.getMessage());
                    if (!continueOnError) {
                        return errorCount;
                    }
                }
            }
        }
        return errorCount;
    }

    /**
     * Recursively collect all XQuery files (.xq, .xqy, .xquery, .xqm, .xql).
     */
    private static List<File> collectXQueryFiles(File file) {
        List<File> result = new ArrayList<>();
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    result.addAll(collectXQueryFiles(child));
                }
            }
        } else if (isXQueryFile(file.getName())) {
            result.add(file);
        }
        return result;
    }

    private static boolean isXQueryFile(String name) {
        return name.endsWith(".xq") || name.endsWith(".xqy")
                || name.endsWith(".xquery") || name.endsWith(".xqm")
                || name.endsWith(".xql");
    }

    private static void formatFile(String filePath, boolean verify, boolean skipComments) throws Exception {
        Path path = Path.of(filePath);
        String content = Files.readString(path);
        String fileName = path.getFileName().toString().toLowerCase();

        String formatted;
        if (isXQueryFile(fileName)) {
            formatted = XQueryFormatter.format(content, 2, true, skipComments);
            if (verify) {
                try {
                    SimpleNode expectedAst = (SimpleNode) new XParseTree().parseModule(filePath, content);
                    SimpleNode actualAst = (SimpleNode) new XParseTree().parseModule(filePath, formatted);
                    assertAstEquals(expectedAst, actualAst, filePath);
                } catch (Throwable t) {
                    System.err.println("AST verification failed for file " + filePath + ": " + t.getMessage());
                    System.exit(2);
                }
            }
        } else if (fileName.endsWith(".xsl") || fileName.endsWith(".xslt") || fileName.endsWith(".xml")) {
            formatted = XsltFormatter.format(content);
        } else {
            System.err.println("Unknown file type: " + fileName);
            System.exit(1);
            return;
        }

        System.out.print(formatted);
    }

    private static void validateFile(String filePath, Path moduleRoot, Path catalogFile,
            boolean recursive) throws Exception {
        Path file = Path.of(filePath).toAbsolutePath();
        if (!Files.exists(file)) {
            System.err.println("File not found: " + filePath);
            System.exit(1);
        }
        if (moduleRoot == null) {
            moduleRoot = detectModuleRoot(file);
        }
        List<XQueryError> errors = XQueryValidator.validate(file, moduleRoot, catalogFile);
        String normalizedInput = file.normalize().toString();
        boolean hasError = false;
        for (XQueryError e : errors) {
            // Without --recursive, only report diagnostics for the requested file itself.
            // Imported module diagnostics are still validated but silently omitted.
            if (!recursive && !normalizedInput.equals(
                    e.getFile() == null ? null : Path.of(e.getFile()).normalize().toString())) {
                continue;
            }
            System.err.println(e);
            if (e.getSeverity() == XQueryError.Severity.ERROR) hasError = true;
        }
        if (hasError) System.exit(1);
    }

    /**
     * Print the import dependency tree for the given entry module.
     *
     * <p>Uses DFS traversal. Modules already on the current path are printed
     * with a {@code [circular]} label. Modules whose source cannot be resolved
     * are printed with a {@code [not found]} label. Each module is shown with
     * its path relative to the module root where possible.
     */
    private static void depsTree(String filePath, Path moduleRoot) throws Exception {
        Path file = Path.of(filePath).toAbsolutePath().normalize();
        if (!Files.exists(file)) {
            System.err.println("File not found: " + filePath);
            System.exit(1);
        }
        if (moduleRoot == null) {
            moduleRoot = detectModuleRoot(file);
        }
        Path root = moduleRoot.toAbsolutePath().normalize();
        XQueryValidator.FileSystemURIResolver resolver =
                new XQueryValidator.FileSystemURIResolver(root);
        XParseTree parser = new XParseTree();
        parser.loadCatalogResources(); // populates hasKnownNamespaceUri for [catalog] labels

        // Label to display for a resolved absolute path
        java.util.function.Function<String, String> label = absPath -> {
            try {
                Path p = Path.of(absPath).normalize();
                return root.relativize(p).toString();
            } catch (Exception e) {
                return absPath;
            }
        };

        // DFS stack: each entry = (absPath, base, displayLabel, indent, isLast)
        // We use an explicit stack to print tree lines correctly.
        // Track the full DFS path (ancestor chain) to detect cycles.
        System.out.println(label.apply(file.toString()));
        Deque<String> ancestorPath = new ArrayDeque<>();
        Set<String> globalSeen = new LinkedHashSet<>();
        printDepsTree(file.toString(), file.toString(), resolver, parser, label,
                "", true, ancestorPath, globalSeen);
    }

    /**
     * Recursively print the dependency subtree rooted at {@code absPath}.
     *
     * @param absPath     absolute path of the module to expand
     * @param base        base URI passed to the resolver when resolving children
     * @param resolver    filesystem resolver
     * @param parser      shared parse tree (only used for import extraction)
     * @param label       converts an absolute path to a display label
     * @param indent      current indentation prefix (composed of "│  " and "   ")
     * @param isLast      whether this node is the last child of its parent
     * @param ancestorPath DFS path from root to parent (for cycle detection)
     * @param globalSeen  all modules already fully expanded (to avoid re-printing
     *                    large shared subtrees — prints {@code [already shown]} instead)
     */
    private static void printDepsTree(
            String absPath,
            String base,
            XQueryValidator.FileSystemURIResolver resolver,
            XParseTree parser,
            java.util.function.Function<String, String> label,
            String indent,
            boolean isLast,
            Deque<String> ancestorPath,
            Set<String> globalSeen) {

        // Resolve children of absPath
        String content;
        try {
            content = Files.readString(Path.of(absPath));
        } catch (IOException e) {
            return; // unreadable — already reported by caller's label
        }

        SimpleNode module;
        try {
            module = (SimpleNode) parser.parseModule(absPath, content);
        } catch (Exception e) {
            return; // parse error — skip children
        }

        List<XQueryValidator.Work> imports = XQueryValidator.extractImports(module, base);

        ancestorPath.addLast(absPath);
        for (int i = 0; i < imports.size(); i++) {
            XQueryValidator.Work imp = imports.get(i);
            boolean last = (i == imports.size() - 1);
            String connector = last ? "└── " : "├── ";
            String childIndent = indent + (last ? "    " : "│   ");

            // Resolve the import to an absolute path
            javax.xml.transform.Source src;
            String childAbs;
            try {
                src = resolver.resolve(imp.href(), imp.base());
                childAbs = (src != null && src.getSystemId() != null)
                        ? Path.of(src.getSystemId()).normalize().toString() : null;
            } catch (Exception e) {
                childAbs = null;
            }

            if (childAbs == null) {
                // Check whether the namespace URI is covered by the built-in catalog.
                // If so, label it [catalog]; otherwise it is genuinely missing.
                String nsUri = imp.nsUri();
                boolean inCatalog = nsUri != null && parser.hasKnownNamespaceUri(nsUri);
                String tag = inCatalog ? "  [catalog]" : "  [not found]";
                System.out.println(indent + connector + imp.href() + tag);
                continue;
            }

            // Cycle detection: is this module an ancestor in the current DFS path?
            if (ancestorPath.contains(childAbs)) {
                System.out.println(indent + connector + label.apply(childAbs) + "  [circular]");
                continue;
            }

            // Already fully expanded elsewhere in the tree?
            if (globalSeen.contains(childAbs)) {
                System.out.println(indent + connector + label.apply(childAbs) + "  [already shown]");
                continue;
            }

            System.out.println(indent + connector + label.apply(childAbs));
            printDepsTree(childAbs, childAbs, resolver, parser, label,
                    childIndent, last, ancestorPath, globalSeen);
        }
        ancestorPath.removeLast();
        globalSeen.add(absPath);
    }

    /**
     * Auto-detect the module root for a MarkLogic-style XQuery project.
     *
     * <p>Reads the entry file and extracts the first absolute {@code at} URI
     * (one starting with {@code /}). Then walks up the ancestor directories of
     * the entry file until it finds one where
     * {@code ancestor / atUri.substring(1)} exists on disk. That ancestor is
     * the module root.
     *
     * <p>Falls back to the current working directory when no absolute import
     * is found or no ancestor resolves it.
     *
     * @param entryFile absolute path to the entry XQuery file
     * @return the detected (or fallback) module root directory
     */
    private static Path detectModuleRoot(Path entryFile) {
        String content;
        try {
            content = Files.readString(entryFile);
        } catch (IOException e) {
            return Path.of(System.getProperty("user.dir"));
        }

        // Find first absolute at-URI: at "/some/path.xqy"
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("\\bat\\s+\"(/[^\"]+)\"")
                .matcher(content);
        if (!m.find()) {
            return Path.of(System.getProperty("user.dir"));
        }
        String atPath = m.group(1); // e.g. "/lib/xquery/commons/utils.xqy"

        // Walk up ancestors looking for one where atPath resolves to an existing file
        Path dir = entryFile.getParent();
        while (dir != null) {
            Path candidate = dir.resolve(atPath.substring(1)).normalize();
            if (Files.exists(candidate)) {
                return dir;
            }
            dir = dir.getParent();
        }
        return Path.of(System.getProperty("user.dir"));
    }

    private static void assertAstEquals(SimpleNode expected, SimpleNode actual, String file) {
        assertAstEquals(expected, actual, false, file);
    }

    /**
     * Compares two AST nodes recursively.
     * DirElemConstructor subtrees are excluded from deep comparison because the
     * formatter copies them verbatim with extractSource().trim(), which changes
     * interior whitespace and therefore the ElementContentChar child counts.
     * We verify only that the DirElemConstructor node itself matches.
     */
    private static void assertAstEquals(SimpleNode expected, SimpleNode actual, boolean insideDirElem, String file) {
        if (expected.getId() != actual.getId()) {
            throw new RuntimeException(
                    "AST node type mismatch: expected " + expected.getId() + " but was " + actual.getId() + " in file "
                            + file);
        }

        // DirElemConstructor subtrees are skipped entirely: the formatter rewrites
        // element content via extractSource().trim(), which changes whitespace and
        // therefore ElementContentChar child counts. Matching node type (above) is
        // enough.
        if (insideDirElem || expected.getId() == XParserTreeConstants.JJTDIRELEMCONSTRUCTOR)
            return;

        String ext = expected.getValue() == null ? "" : expected.getValue().trim();
        String act = actual.getValue() == null ? "" : actual.getValue().trim();
        if (!ext.equals(act)) {
            throw new RuntimeException("AST node value mismatch for " + expected.toString()
                    + ": expected '" + ext + "' but was '" + act + "' for file " + file);
        }

        if (expected.jjtGetNumChildren() != actual.jjtGetNumChildren()) {
            throw new RuntimeException("AST children count mismatch for " + expected.toString()
                    + ": expected " + expected.jjtGetNumChildren() + " but was " + actual.jjtGetNumChildren()
                    + " for line" + actual.beginLine + "-" + actual.endLine
                    + " and " + expected.beginLine + "-" + expected.endLine + " for file " + file);
        }

        for (int i = 0; i < expected.jjtGetNumChildren(); i++) {
            assertAstEquals((SimpleNode) expected.jjtGetChild(i), (SimpleNode) actual.jjtGetChild(i), false, file);
        }
    }

    private static void printHelp() {
        System.out.println("xquery-support — XQuery/XSLT tools");
        System.out.println();
        System.out.println("Usage:");
        System.out.println("  [options] <path..>  Parse XQuery files/directories");
        System.out.println("  --format [--verify] [--skip-comments] <file>  Format a file");
        System.out.println("  --validate [--root <dir>] [--catalog <file>] [--recursive] <file>  Validate references");
        System.out.println("  --deps [--root <dir>] <file>  Print import dependency tree");
        System.out.println("  --lsp                Start LSP language server");
        System.out.println("  --help               Show this help");
        System.out.println();
        System.out.println("Parse options:");
        System.out.println("  -xml                 Output XML representation");
        System.out.println("  -verbose             Output AST tree");
        System.out.println("  -continue-on-error   Continue on parse errors (default: exit on first error)");
        System.out.println();
        System.out.println("Validate options:");
        System.out.println("  --root <dir>         Module root for resolving absolute at-URIs");
        System.out.println("                       (default: auto-detected from entry file imports)");
        System.out.println("  --catalog <file>     Extra prefix=uri properties for known namespaces");
        System.out.println("  --recursive          Also report diagnostics from imported modules");
        System.out.println("                       (default: only report diagnostics for the input file)");
        System.out.println();
        System.out.println("Deps options:");
        System.out.println("  --root <dir>         Module root for resolving absolute at-URIs");
        System.out.println("                       (default: auto-detected from entry file imports)");
        System.out.println();
        System.out.println("Default: print file name and any error, exit on first error.");
    }
}
