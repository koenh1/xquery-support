package org.w3c.xq30;

import org.w3c.xq30.format.XQueryFormatter;
import org.w3c.xq30.format.XsltFormatter;
import org.w3c.xq30.lsp.ServerLauncher;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Main entry point with CLI switches.
 * <ul>
 *   <li>{@code --lsp} — Start the LSP language server (stdin/stdout)</li>
 *   <li>{@code --format <file>} — Format a file and print to stdout</li>
 *   <li>(default) — Legacy XParseTree behavior</li>
 * </ul>
 */
public class Main {

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            // Default: legacy XParseTree entry point
            XParseTree.main(args);
            return;
        }

        switch (args[0]) {
            case "--lsp":
                ServerLauncher.main(args);
                break;

            case "--format":
                if (args.length < 2) {
                    System.err.println("Usage: --format <file>");
                    System.exit(1);
                }
                formatFile(args[1]);
                break;

            case "--help":
                printHelp();
                break;

            default:
                // Pass through to XParseTree for backward compatibility
                XParseTree.main(args);
                break;
        }
    }

    private static void formatFile(String filePath) throws Exception {
        Path path = Path.of(filePath);
        String content = Files.readString(path);
        String fileName = path.getFileName().toString().toLowerCase();

        String formatted;
        if (fileName.endsWith(".xq") || fileName.endsWith(".xquery") || fileName.endsWith(".xqm")
                || fileName.endsWith(".xqy")) {
            formatted = XQueryFormatter.format(content);
        } else if (fileName.endsWith(".xsl") || fileName.endsWith(".xslt") || fileName.endsWith(".xml")) {
            formatted = XsltFormatter.format(content);
        } else {
            System.err.println("Unknown file type: " + fileName);
            System.exit(1);
            return;
        }

        System.out.print(formatted);
    }

    private static void printHelp() {
        System.out.println("xquery-support — XQuery/XSLT tools");
        System.out.println();
        System.out.println("Usage:");
        System.out.println("  (no args)          Parse directories (legacy mode)");
        System.out.println("  --lsp              Start LSP language server");
        System.out.println("  --format <file>    Format a file and print to stdout");
        System.out.println("  --help             Show this help");
    }
}
