package org.w3c.xq30.format;

import org.w3c.xq30.*;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Formats XQuery source code by parsing it and re-emitting with
 * consistent indentation.
 * <p>
 * Uses a token-stream approach: validates by parsing, collects all tokens,
 * then rebuilds the source with normalized whitespace and structural indentation.
 * <p>
 * Style: 2-space indent, opening brace on same line, no line wrapping.
 */
public class XQueryFormatter {

    /** Keywords that decrease indent and start on a new line. */
    private static final Set<String> DEDENT_BEFORE = Set.of(
        "return", "else", "then"
    );

    /** Keywords that start a new clause at the same indent level. */
    private static final Set<String> CLAUSE_KEYWORDS = Set.of(
        "where", "order", "group", "count", "catch", "case", "default"
    );

    /** Keywords that start a FLWOR clause (indent body). */
    private static final Set<String> FLWOR_START = Set.of(
        "for", "let", "some", "every"
    );

    public static String format(String source) {
        return format(source, 2, true);
    }

    public static String format(String source, int tabSize, boolean insertSpaces) {
        // Tokenize directly — the lexer handles MarkLogic and other XQuery
        // dialects even when the parser can't validate them.
        XParser tokenizer = new XParser(new StringReader(source));
        List<Token> tokens = collectTokens(tokenizer);
        if (tokens.isEmpty()) return source;

        String indent = insertSpaces ? " ".repeat(tabSize) : "\t";
        return reformatTokens(tokens, indent);
    }

    private static List<Token> collectTokens(XParser parser) {
        List<Token> tokens = new ArrayList<>();
        try {
            Token t = parser.getNextToken();
            while (t.kind != 0) {
                tokens.add(t);
                t = parser.getNextToken();
            }
        } catch (Exception | TokenMgrError e) {
            // Token stream exhausted or invalid input — return what we have
        }
        return tokens;
    }

    private static String reformatTokens(List<Token> tokens, String indent) {
        StringBuilder sb = new StringBuilder();
        int depth = 0;
        boolean atLineStart = true;  // true when we're at the beginning of a line (need indent)
        String lastStartKw = "";
        boolean inXmlTag = false;

        for (int i = 0; i < tokens.size(); i++) {
            Token tok = tokens.get(i);
            String img = tok.image;
            Token prev = i > 0 ? tokens.get(i - 1) : null;
            Token next = i < tokens.size() - 1 ? tokens.get(i + 1) : null;
            String lower = img.toLowerCase();

            // Delay setting inXmlTag to false until AFTER the > is printed
            if (img.equals("<") || img.equals("</")) {
                if (isTagStart(tok, prev)) inXmlTag = true;
            }

            if (inXmlTag && img.trim().isEmpty() && !img.isEmpty()) {
                continue;
            }

            // Notice we use the "enter" or "in" state here
            boolean isBlockBrace = !inXmlTag;

            // === Closing brace: dedent, new line ===
            if (img.equals("}") && isBlockBrace) {
                depth = Math.max(0, depth - 1);
                if (!atLineStart) {
                    newline(sb, depth, indent);
                    atLineStart = true;
                }
                writeIndent(sb, atLineStart, depth, indent);
                sb.append("}");
                atLineStart = false;
                lastStartKw = "}";

                if (next != null && !next.image.equals(";") && !next.image.equals(",")
                    && !next.image.equals(")") && !next.image.equals("}") && !next.image.equals("</")) {
                    newline(sb, depth, indent);
                    atLineStart = true;
                }
                continue;
            }

            // === Semicolons ===
            if (img.equals(";")) {
                sb.append(";");
                atLineStart = false;
                if (next != null && depth == 0) {
                    sb.append("\n");  // blank line between top-level declarations
                    newline(sb, depth, indent);
                    atLineStart = true;
                }
                continue;
            }

            // === Opening brace: same line, indent next ===
            if (img.equals("{") && isBlockBrace) {
                if (!atLineStart && needsSpaceBefore(img, prev, inXmlTag)) sb.append(" ");
                sb.append("{");
                depth++;
                newline(sb, depth, indent);
                atLineStart = true;
                continue;
            }

            // === FLWOR start keywords (for, let): new line, same depth ===
            if (FLWOR_START.contains(lower) && !isAfterOpenParen(prev)) {
                if (!atLineStart) {
                    newline(sb, depth, indent);
                    atLineStart = true;
                }
                int extra = isContinuation(lower, lastStartKw) ? 1 : 0;
                writeIndent(sb, atLineStart, depth + extra, indent);
                sb.append(img);
                atLineStart = false;
                lastStartKw = lower;
                continue;
            }

            // === return/then/else: new line, same depth ===
            if (DEDENT_BEFORE.contains(lower)) {
                if (!atLineStart) {
                    newline(sb, depth, indent);
                    atLineStart = true;
                }
                int extra = isContinuation(lower, lastStartKw) ? 1 : 0;
                writeIndent(sb, atLineStart, depth + extra, indent);
                sb.append(img);
                atLineStart = false;
                lastStartKw = lower;
                continue;
            }

            // === Clause keywords (where, order, group, count, catch): new line at depth ===
            if (CLAUSE_KEYWORDS.contains(lower) && !atLineStart) {
                newline(sb, depth, indent);
                atLineStart = true;
                int extra = isContinuation(lower, lastStartKw) ? 1 : 0;
                writeIndent(sb, atLineStart, depth + extra, indent);
                sb.append(img);
                atLineStart = false;
                lastStartKw = lower;
                continue;
            }

            // === declare: new line at top level ===
            if (lower.equals("declare") && !atLineStart) {
                newline(sb, depth, indent);
                atLineStart = true;
                writeIndent(sb, atLineStart, depth, indent);
                sb.append(img);
                atLineStart = false;
                lastStartKw = "declare";
                continue;
            }

            // === Regular token ===
            if (atLineStart) {
                int extra = isContinuation(lower, lastStartKw) ? 1 : 0;
                writeIndent(sb, true, depth + extra, indent);
                sb.append(img);
                atLineStart = false;
                if (lower.matches("^[a-z]+$")) lastStartKw = lower;
            } else {
                if (needsSpaceBefore(img, prev, inXmlTag)) {
                    sb.append(" ");
                }
                sb.append(img);
            }

            if (img.equals(">") || img.equals("/>")) {
                if (inXmlTag) inXmlTag = false;
            }
        }

        String result = sb.toString().stripTrailing();
        return result.isEmpty() ? "" : result + "\n";
    }

    /**
     * Start a new line. Does NOT write indent — that's done by the next token emission.
     */
    private static void newline(StringBuilder sb, int depth, String indent) {
        // Remove trailing spaces from current line
        while (sb.length() > 0 && sb.charAt(sb.length() - 1) == ' ') {
            sb.setLength(sb.length() - 1);
        }
        sb.append("\n");
    }

    /**
     * Write indentation if we're at the start of a line.
     */
    private static void writeIndent(StringBuilder sb, boolean atLineStart, int depth, String indent) {
        if (atLineStart) {
            for (int i = 0; i < depth; i++) {
                sb.append(indent);
            }
        }
    }

    private static boolean isContinuation(String currentKw, String lastStartKw) {
        if (lastStartKw == null || lastStartKw.isEmpty()) return false;
        switch (currentKw) {
            case "let": case "where": case "order": case "group": case "count": case "return":
                return Set.of("for", "let", "where", "order", "group", "count").contains(lastStartKw);
            case "catch":
                return Set.of("try", "catch").contains(lastStartKw);
            default:
                return false;
        }
    }

    private static boolean isAfterOpenParen(Token prev) {
        return prev != null && prev.image.equals("(");
    }

    private static boolean isTagStart(Token current, Token prev) {
        if (!current.image.equals("<") && !current.image.equals("</")) return false;
        if (current.image.equals("</")) return true;
        if (prev == null) return true;
        String p = prev.image;
        if (p.matches("^[a-zA-Z_][a-zA-Z0-9_:\\.\\-]*$")) return false; 
        if (p.matches("^[0-9]+.*")) return false;
        if (p.equals(")") || p.equals("]") || p.equals("}") || p.equals("\"") || p.equals("'")) return false;
        return true;
    }

    private static boolean needsSpaceBefore(String current, Token prev, boolean inXmlTag) {
        if (prev == null) return false;
        String p = prev.image;

        if (inXmlTag) {
            if (p.equals("<") || p.equals("</")) return false;
            if (current.equals(">") || current.equals("/>")) return false;
            if (current.equals("=") || p.equals("=")) return false;
            if (current.equals("{") || p.equals("{")) return false;
            if (current.equals("}") || p.equals("}")) return false;
        }

        // No space between XML tags and enclosed expressions
        if (p.equals(">") && current.equals("{")) return false;
        if (p.equals("}") && current.equals("</")) return false;

        // No space after opening delimiters
        if (p.equals("(") || p.equals("[") || p.equals("$") || p.equals("@")) return false;
        // Space before open paren only for specific control keywords
        if (current.equals("(")) {
            if (p.equals("if") || p.equals("switch") || p.equals("typeswitch") || 
                p.equals("catch") || p.equals("return") || p.equals("in") || 
                p.equals("as") || p.equals("of")) return true;
            if (p.matches("^[a-zA-Z_][a-zA-Z0-9_:\\.\\-]*$")) return false;
            return true;
        }
        // No space before closing delimiters or punctuation
        if (current.equals(")") || current.equals("]") || current.equals(",")
            || current.equals(";") || current.equals(":")) return false;
        // No space around ::
        if (current.equals("::") || p.equals("::")) return false;
        // No space after $
        if (p.equals("$")) return false;
        // No space around / and // in paths (unless after a keyword)
        if ((current.equals("/") || current.equals("//")) && !isKeyword(p)) return false;
        if ((p.equals("/") || p.equals("//")) && !isKeyword(current)) return false;

        return true;
    }

    private static boolean isKeyword(String s) {
        return switch (s.toLowerCase()) {
            case "return", "for", "let", "where", "order", "group", "count",
                 "if", "then", "else", "some", "every", "declare", "function",
                 "variable", "as", "in", "at", "by", "import", "module",
                 "namespace", "xquery", "version", "encoding", "instance",
                 "of", "cast", "castable", "treat", "and", "or", "div",
                 "mod", "eq", "ne", "lt", "le", "gt", "ge", "is",
                 "to", "intersect", "union", "except", "satisfies",
                 "typeswitch", "switch", "try", "catch", "external",
                 "ascending", "descending", "empty", "greatest", "least",
                 "stable", "allowing", "collation" -> true;
            default -> false;
        };
    }
}
