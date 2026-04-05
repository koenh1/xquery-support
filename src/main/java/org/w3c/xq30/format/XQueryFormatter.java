package org.w3c.xq30.format;

import org.w3c.xq30.SimpleNode;
import org.w3c.xq30.XParser;
import org.w3c.xq30.XParserDefaultVisitor;
import org.w3c.xq30.XParserTreeConstants;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

public class XQueryFormatter extends XParserDefaultVisitor {
    private StringBuilder output = new StringBuilder();
    private int depth = 0;
    private int lineOffset = 0;
    private final int maxLineLength = 80;
    private String indentStr = "  ";
    private String[] sourceLines;

    /** Comment locations provided by the parser, indexed in source order. */
    private List<CommentLocation> comments = new ArrayList<>();
    /** Index into {@link #comments} of the next comment not yet emitted. */
    private int nextCommentIdx = 0;
    /** When true, comments are silently dropped rather than emitted. */
    private boolean skipComments = false;

    public XQueryFormatter() {
    }

    public static String format(String input) {
        return format(input, 2, true, false);
    }

    public static String format(String input, int tabSize, boolean insertSpaces) {
        return format(input, tabSize, insertSpaces, false);
    }

    private static class CommentLocation {
        int beginLine;
        int endLine;
        int beginColumn;
        int endColumn;

        CommentLocation(Long start, Long end) {
            this.beginLine = (int) (start.longValue() >> 32);
            this.endLine = (int) (end.longValue() >> 32);
            this.beginColumn = start.intValue();
            this.endColumn = end.intValue();
        }

        public String toString() {
            return "comment " + beginLine + "," + beginColumn + "-" + endLine + "," + endColumn;
        }
    }

    public static String format(String input, int tabSize, boolean insertSpaces, boolean skipComments) {
        try {
            XParser parser = new XParser(new StringReader(input));
            SimpleNode tree = parser.START();
            List<CommentLocation> comments = new ArrayList<>();
            XQueryFormatter formatter = new XQueryFormatter();
            formatter.indentStr = insertSpaces ? " ".repeat(tabSize) : "\t";
            formatter.sourceLines = input.split("\n", -1);
            formatter.comments = comments;
            formatter.skipComments = skipComments;
            for (int i = 0; i < parser.token_source.commentEnd.size(); i++) {
                comments.add(new CommentLocation((Long) parser.token_source.commentStart.get(i),
                        (Long) parser.token_source.commentEnd.get(i)));
            }
            return formatter.format(tree);
        } catch (Throwable t) {
            // Formatting failed / parse failed, return original source
            return input;
        }
    }

    public String format(SimpleNode tree) {
        visit(tree, null);
        // Emit any trailing comments that appear after the last AST node
        emitPendingComments(Integer.MAX_VALUE);
        String result = output.toString();
        if (!result.endsWith("\n")) {
            result += "\n";
        }
        return result;
    }

    private void append(String str) {
        if (lineOffset == 0) {
            // Flush any pending comments before writing new content on a fresh line.
            // This handles leaf-node values (e.g. literals) that bypass nl().
            // Also fires at the very start of the output (output.length()==0) so that
            // comments before the first expression are emitted first.
            if (currentSourceLine > 0) {
                emitPendingComments(currentSourceLine);
            }
            if (output.length() > 0) {
                output.append(indentStr.repeat(depth));
                lineOffset += indentStr.length() * depth;
            }
        }
        output.append(str);
        // Simple lineOffset tracking
        int lastNewline = str.lastIndexOf('\n');
        if (lastNewline >= 0) {
            lineOffset = str.length() - lastNewline - 1;
        } else {
            lineOffset += str.length();
        }
    }

    /**
     * Tracks the highest source line number reached during traversal.
     * Updated at the top of visit(); used by nl() to flush comments
     * that are now "behind" the current position in the source.
     */
    private int currentSourceLine = 0;

    private void nl() {
        // Flush any pending comments whose beginLine < currentSourceLine.
        if (currentSourceLine > 0) {
            emitPendingComments(currentSourceLine);
        }
        if (lineOffset > 0) {
            output.append("\n");
            lineOffset = 0;
        }
    }

    /**
     * Emits a blank separator line WITHOUT triggering comment emission.
     * Used between declarations so the separator appears BEFORE any comment
     * that belongs to the next declaration.
     */
    private void blankLine() {
        if (lineOffset > 0) {
            output.append('\n');
            lineOffset = 0;
        }
        output.append('\n');
    }

    private void space() {
        if (lineOffset > 0 && output.charAt(output.length() - 1) != ' ') {
            append(" ");
        }
    }

    private String formatSubTree(SimpleNode node) {
        XQueryFormatter subFormatter = new XQueryFormatter();
        subFormatter.depth = 0; // format at depth=0; caller re-indents continuation lines
        subFormatter.indentStr = this.indentStr;
        subFormatter.sourceLines = this.sourceLines;
        // Pass comments through so hooks inside the subtree (e.g. inside inline
        // functions)
        // can emit them. Sync the consumed index back afterwards so they aren't
        // re-emitted.
        subFormatter.comments = this.comments;
        subFormatter.nextCommentIdx = this.nextCommentIdx;
        subFormatter.visit(node, null);
        this.nextCommentIdx = subFormatter.nextCommentIdx;
        return subFormatter.output.toString();
    }

    /**
     * Emits all pending comments whose beginLine is < beforeLine.
     * The comment text is read verbatim from sourceLines so multi-line comments are
     * preserved.
     */
    private void emitPendingComments(int beforeLine) {
        while (nextCommentIdx < comments.size()) {
            CommentLocation c = comments.get(nextCommentIdx);
            if (c.beginLine >= beforeLine)
                break;
            nextCommentIdx++;
            // Extract the raw comment text from sourceLines.
            // The parser records beginColumn pointing to the ':' in '(:' (i.e., column of
            // the
            // second char), so we subtract 2 to get the 0-based index of the opening '('.
            // endColumn points to the last char of ':)', so substring(0, endColumn) is
            // inclusive.
            String commentText;
            if (sourceLines == null)
                continue;
            int startIdx = Math.max(0, c.beginColumn - 2); // include the '(' before ':'
            if (c.beginLine == c.endLine) {
                // Single-line comment: (: comment :)
                String line = sourceLines[c.beginLine - 1];
                commentText = line.substring(startIdx, c.endColumn).trim();
            } else {
                // Multi-line comment
                StringBuilder sb = new StringBuilder();
                sb.append(sourceLines[c.beginLine - 1].substring(startIdx).stripTrailing());
                for (int i = c.beginLine; i < c.endLine - 1; i++) {
                    sb.append('\n').append(sourceLines[i].stripTrailing());
                }
                String lastLine = sourceLines[c.endLine - 1].substring(0, c.endColumn).stripTrailing();
                sb.append('\n').append(lastLine);
                commentText = sb.toString();
            }
            nl();
            if (!skipComments) {
                append(commentText);
                nl();
            }
        }
    }

    /**
     * Returns the source line where node's content actually begins.
     * JavaCC's jjtOpen() captures parser.token.beginLine (the *preceding* token),
     * so node.beginLine can be unreliable at rule boundaries. Walking to the first
     * leaf with a positive beginLine gives the correct line number.
     */
    private int firstChildLine(SimpleNode node) {
        if (node.beginLine > 0 && node.jjtGetNumChildren() == 0)
            return node.beginLine;
        for (int i = 0; i < node.jjtGetNumChildren(); i++) {
            int line = firstChildLine(node.getChild(i));
            if (line > 0)
                return line;
        }
        return node.beginLine > 0 ? node.beginLine : Integer.MAX_VALUE;
    }

    private String reindent(String s) {
        String prefix = indentStr.repeat(depth);
        // Scan character by character so we can skip newlines that fall inside
        // XQuery string literals (both single- and double-quoted). Blindly
        // replacing every '\n' would corrupt the content of multiline strings.
        StringBuilder sb = new StringBuilder();
        char inQuote = 0; // 0 = outside, '\'' = inside single, '"' = inside double
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (inQuote == 0) {
                if (c == '\'' || c == '"') {
                    inQuote = c;
                } else if (c == '\n') {
                    sb.append('\n');
                    sb.append(prefix);
                    continue;
                }
            } else if (c == inQuote) {
                // Check for doubled-quote escape ('' or "")
                if (i + 1 < s.length() && s.charAt(i + 1) == inQuote) {
                    sb.append(c); // first of the pair
                    i++; // the second will be appended below
                } else {
                    inQuote = 0;
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }

    private String extractSource(SimpleNode node) {
        if (node.beginLine == 0 || node.endLine == 0) {
            System.err.println("extractSource failed: bounds are 0 for " + node.toString());
            return "";
        }
        if (sourceLines == null)
            return "";
        try {
            if (node.beginLine == node.endLine) {
                return sourceLines[node.beginLine - 1].substring(node.beginColumn - 1, node.endColumn);
            }
            StringBuilder sb = new StringBuilder();
            sb.append(sourceLines[node.beginLine - 1].substring(node.beginColumn - 1)).append('\n');
            for (int i = node.beginLine; i < node.endLine - 1; i++) {
                sb.append(sourceLines[i]).append('\n');
            }
            sb.append(sourceLines[node.endLine - 1], 0, node.endColumn);
            return sb.toString();
        } catch (Exception e) {
            System.err.println("extractSource failed for " + node.toString() + ": " + e.getMessage());
            e.printStackTrace();
            return "";
        }
    }

    private void indent() {
        depth++;
    }

    private void outdent() {
        if (depth > 0)
            depth--;
    }

    @Override
    public Object visit(SimpleNode node, Object data) {
        // Advance source-line tracker so nl() knows which comments to flush.
        int line = firstChildLine(node);
        if (line > 0 && line < Integer.MAX_VALUE) {
            currentSourceLine = Math.max(currentSourceLine, line);
        }

        switch (node.getId()) {
            case XParserTreeConstants.JJTSTART:
            case XParserTreeConstants.JJTMODULE:
            case XParserTreeConstants.JJTPROLOG:
                node.childrenAccept(this, data);
                return data;

            case XParserTreeConstants.JJTLIBRARYMODULE:
                // ModuleDecl (already emits blank line after itself) + Prolog
                node.childrenAccept(this, data);
                return data;

            case XParserTreeConstants.JJTMAINMODULE: {
                // Children are: Prolog QueryBody (Separator (Prolog QueryBody)?)*
                // Separators here are the inter-statement ';' between query blocks.
                // The ';' at the end of prolog declarations is emitted by each declaration
                // handler (e.g. NamespaceDecl emits "declare namespace foo = ...;"),
                // so JJTSEPARATOR inside Prolog is intentionally ignored (see below).
                //
                // We track the output length at entry so that a VersionDecl written
                // by a sibling Module child doesn't trigger a spurious blank line before
                // the first MainModule child.
                int startLen = output.length();
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    SimpleNode child = node.getChild(i);
                    if (child.getId() == XParserTreeConstants.JJTSEPARATOR) {
                        // Inter-statement ';' — emit on the same line as the preceding body expr
                        append(";");
                    } else {
                        // Add a blank line if we've already written content within this
                        // MainModule (avoids blank line before the very first child when output
                        // already has content from a preceding VersionDecl sibling node).
                        if (output.length() > startLen) {
                            nl();
                            output.append("\n");
                            lineOffset = 0;
                        }
                        child.jjtAccept(this, data);
                    }
                }
                return data;
            }

            case XParserTreeConstants.JJTSEPARATOR:
                // JJTSEPARATOR appears as a child of Prolog declarations (the ';' terminating
                // each declaration is already emitted by the declaration handler itself).
                // Silently skip — do NOT emit a second ';'.
                return data;

            case XParserTreeConstants.JJTSTRINGLITERAL:
            case XParserTreeConstants.JJTINTEGERLITERAL:
            case XParserTreeConstants.JJTDECIMALLITERAL:
            case XParserTreeConstants.JJTDOUBLELITERAL:
                if (node.getValue() != null) {
                    append(node.getValue());
                } else if (node.getId() == XParserTreeConstants.JJTSTRINGLITERAL) {
                    append("\"");
                    node.childrenAccept(this, data);
                    append("\"");
                }
                return data;

            case XParserTreeConstants.JJTOBJECTNODEENTRY:
                node.getChild(0).jjtAccept(this, data);
                append(": ");
                node.getChild(1).jjtAccept(this, data);
                return data;

            case XParserTreeConstants.JJTOBJECTNODECONSTRUCTOR:
                append("object-node ");
                boolean firstEntry = true;
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    SimpleNode child = node.getChild(i);
                    if (child.getId() == XParserTreeConstants.JJTLBRACE) {
                        append("{");
                        indent();
                        nl();
                    } else if (child.getId() == XParserTreeConstants.JJTRBRACE) {
                        outdent();
                        nl();
                        append("}");
                    } else if (child.getId() == XParserTreeConstants.JJTOBJECTNODEENTRY) {
                        if (!firstEntry) {
                            append(",");
                            nl();
                        }
                        child.jjtAccept(this, data);
                        firstEntry = false;
                    } else {
                        child.jjtAccept(this, data);
                    }
                }
                return data;

            case XParserTreeConstants.JJTARRAYNODECONSTRUCTOR:
                // Children: Lbrace, item0, item1, ..., itemN, Rbrace
                // Commas are consumed by the parser and not stored as AST nodes.
                // Only apply comma-separated treatment when there are multiple items.
                append("array-node ");
                if (node.jjtGetNumChildren() > 3) {
                    // Multiple comma-separated items
                    boolean firstArrayItem = true;
                    for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                        SimpleNode child = node.getChild(i);
                        if (child.getId() == XParserTreeConstants.JJTLBRACE) {
                            append("{");
                            indent();
                            nl();
                        } else if (child.getId() == XParserTreeConstants.JJTRBRACE) {
                            outdent();
                            nl();
                            append("}");
                        } else {
                            if (!firstArrayItem) {
                                append(",");
                                nl();
                            }
                            child.jjtAccept(this, data);
                            firstArrayItem = false;
                        }
                    }
                } else {
                    // Single expression body (FLWOR, typeswitch, etc.): emit as-is
                    node.childrenAccept(this, data);
                }
                return data;

            case XParserTreeConstants.JJTNULLNODECONSTRUCTOR:
                append("null-node{}");
                return data;

            case XParserTreeConstants.JJTANYKINDTEST:
                append("node()");
                return data;

            case XParserTreeConstants.JJTBINARYKINDTEST:
                append("binary()");
                return data;

            case XParserTreeConstants.JJTOBJECTNODETEST:
                append("object-node()");
                return data;

            case XParserTreeConstants.JJTARRAYNODETEST:
                append("array-node()");
                return data;

            case XParserTreeConstants.JJTNULLNODETEST:
                append("null-node()");
                return data;

            case XParserTreeConstants.JJTNUMBERNODETEST:
                append("number-node()");
                return data;

            case XParserTreeConstants.JJTBOOLEANNODETEST:
                append("boolean-node()");
                return data;

            case XParserTreeConstants.JJTTEXTTEST:
                append("text()");
                return data;

            case XParserTreeConstants.JJTCOMMENTTEST:
                append("comment()");
                return data;

            case XParserTreeConstants.JJTNAMESPACENODETEST:
                append("namespace-node()");
                return data;

            case XParserTreeConstants.JJTELEMENTTEST:
                append("element(");
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    if (i > 0)
                        append(",");
                    node.getChild(i).jjtAccept(this, data);
                }
                append(")");
                return data;

            case XParserTreeConstants.JJTATTRIBUTETEST:
                append("attribute(");
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    if (i > 0)
                        append(",");
                    node.getChild(i).jjtAccept(this, data);
                }
                append(")");
                return data;

            case XParserTreeConstants.JJTDOCUMENTTEST:
                append("document-node(");
                if (node.jjtGetNumChildren() > 0) {
                    node.childrenAccept(this, data);
                }
                append(")");
                return data;

            case XParserTreeConstants.JJTPITEST:
                append("processing-instruction(");
                if (node.jjtGetNumChildren() > 0) {
                    node.childrenAccept(this, data);
                }
                append(")");
                return data;

            case XParserTreeConstants.JJTSCHEMAELEMENTTEST:
                append("schema-element(");
                if (node.jjtGetNumChildren() > 0) {
                    node.childrenAccept(this, data);
                }
                append(")");
                return data;

            case XParserTreeConstants.JJTSCHEMAATTRIBUTETEST:
                append("schema-attribute(");
                if (node.jjtGetNumChildren() > 0) {
                    node.childrenAccept(this, data);
                }
                append(")");
                return data;

            case XParserTreeConstants.JJTABBREVFORWARDSTEP:
                if (node.getValue() != null) {
                    append(node.getValue());
                }
                node.childrenAccept(this, data);
                return data;

            case XParserTreeConstants.JJTABBREVREVERSESTEP:
                // ".." – parent axis abbreviation; no children
                append("..");
                return data;

            case XParserTreeConstants.JJTAXISSTEP: {
                // AxisStep = (ReverseAxis NodeTest | AbbrevReverseStep)
                // | (ForwardAxis NodeTest | AbbrevForwardStep)
                // optionally followed by PredicateList
                SimpleNode first = node.getChild(0);
                if (first.getId() == XParserTreeConstants.JJTFORWARDAXIS
                        || first.getId() == XParserTreeConstants.JJTREVERSEAXIS) {
                    // Explicit axis: emit "axis-name::" then the NodeTest
                    first.jjtAccept(this, data); // emits the axis name
                    append("::");
                    node.getChild(1).jjtAccept(this, data); // NodeTest
                    // Emit any trailing predicates [expr]
                    for (int i = 2; i < node.jjtGetNumChildren(); i++) {
                        node.getChild(i).jjtAccept(this, data);
                    }
                } else {
                    // Abbreviated step (@ or ..) – delegate entirely (includes any predicates)
                    node.childrenAccept(this, data);
                }
                return data;
            }

            case XParserTreeConstants.JJTFORWARDAXIS:
            case XParserTreeConstants.JJTREVERSEAXIS:
                // Just emit the axis name value (e.g. "descendant-or-self", "parent")
                append(node.getValue());
                return data;

            case XParserTreeConstants.JJTNODETEST:
            case XParserTreeConstants.JJTNAMETEST:
                if (node.getValue() != null) {
                    append(node.getValue()); // e.g. "*", "prefix:*"
                } else {
                    node.childrenAccept(this, data);
                }
                return data;

            case XParserTreeConstants.JJTPREDICATE:
                append("[");
                node.childrenAccept(this, data);
                append("]");
                return data;

            case XParserTreeConstants.JJTTRYCLAUSE:
                append("try ");
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    SimpleNode child = node.getChild(i);
                    if (child.getId() == XParserTreeConstants.JJTLBRACE) {
                        append("{");
                        indent();
                        nl();
                    } else if (child.getId() == XParserTreeConstants.JJTRBRACE) {
                        outdent();
                        nl();
                        append("}");
                    } else {
                        child.jjtAccept(this, data);
                    }
                }
                return data;

            case XParserTreeConstants.JJTCATCHCLAUSE:
                append(" catch ");
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    SimpleNode child = node.getChild(i);
                    if (child.getId() == XParserTreeConstants.JJTLBRACE) {
                        append("{");
                        indent();
                        nl();
                    } else if (child.getId() == XParserTreeConstants.JJTRBRACE) {
                        outdent();
                        nl();
                        append("}");
                    } else {
                        child.jjtAccept(this, data);
                    }
                }
                return data;

            case XParserTreeConstants.JJTCATCHERRORLIST:
                append("(");
                node.childrenAccept(this, data);
                append(")");
                return data;

            case XParserTreeConstants.JJTORDERMODIFIER:
                if (node.jjtGetNumChildren() > 0) {
                    append(" ");
                    node.childrenAccept(this, data);
                }
                return data;

            // ParamOrOptionalParam is a transparent wrapper — delegate to the single child.
            case XParserTreeConstants.JJTPARAMOROPTIONALPARAM:
                node.getChild(0).jjtAccept(this, data);
                return data;

            // OptionalParam: [$param as Type] — MarkLogic optional-argument syntax.
            case XParserTreeConstants.JJTOPTIONALPARAM:
                append("[");
                node.getChild(0).jjtAccept(this, data); // the Param inside
                append("]");
                return data;

            case XParserTreeConstants.JJTPARAM:
                append("$");
                node.getChild(0).jjtAccept(this, data);
                if (node.jjtGetNumChildren() > 1) {
                    node.getChild(1).jjtAccept(this, data);
                }
                return data;

            case XParserTreeConstants.JJTDIRELEMCONSTRUCTOR:
                String raw = extractSource(node);
                int idx = raw.indexOf('<');
                if (idx != -1)
                    raw = raw.substring(idx);
                // For single-line elements just trim and emit as-is.
                if (!raw.contains("\n")) {
                    append(raw.trim());
                    return data;
                }
                // Multi-line: re-indent relative to the current depth so the closing tag
                // aligns with the opening tag and inner content is indented by one level.
                String[] elemLines = raw.split("\n", -1);
                // Find the minimum leading whitespace among lines 1..N (interior + closing).
                // This is the original "base" column of the element's content/closing tag.
                int originalBase = Integer.MAX_VALUE;
                for (int i = 1; i < elemLines.length; i++) {
                    String elemLine = elemLines[i];
                    if (!elemLine.isBlank()) {
                        int leading = elemLine.length() - elemLine.stripLeading().length();
                        if (leading < originalBase)
                            originalBase = leading;
                    }
                }
                if (originalBase == Integer.MAX_VALUE)
                    originalBase = 0;
                // The new base is the current depth expressed as spaces.
                // We always use spaces for the re-indent offset calculation even if
                // indentStr is a tab, since the original source uses spaces.
                String newBase = indentStr.repeat(depth);
                // Emit first line (already at the current append position).
                append(elemLines[0].stripTrailing());
                for (int i = 1; i < elemLines.length; i++) {
                    String elemLine = elemLines[i];
                    int leading = elemLine.isBlank() ? 0 : elemLine.length() - elemLine.stripLeading().length();
                    int relative = Math.max(0, leading - originalBase);
                    nl();
                    output.append(newBase);
                    if (relative > 0)
                        output.append(" ".repeat(relative));
                    output.append(elemLine.stripLeading().stripTrailing());
                    lineOffset = newBase.length() + relative + elemLine.stripLeading().stripTrailing().length();
                }
                return data;

            case XParserTreeConstants.JJTCOMPDOCCONSTRUCTOR:
                append("document ");
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    SimpleNode child = node.getChild(i);
                    if (child.getId() == XParserTreeConstants.JJTLBRACE) {
                        append("{");
                        indent();
                        nl();
                    } else if (child.getId() == XParserTreeConstants.JJTRBRACE) {
                        outdent();
                        nl();
                        append("}");
                    } else {
                        child.jjtAccept(this, data);
                    }
                }
                return data;

            case XParserTreeConstants.JJTCOMPTEXTCONSTRUCTOR:
                append("text ");
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    SimpleNode child = node.getChild(i);
                    if (child.getId() == XParserTreeConstants.JJTLBRACE) {
                        append("{");
                        indent();
                        nl();
                    } else if (child.getId() == XParserTreeConstants.JJTRBRACE) {
                        outdent();
                        nl();
                        append("}");
                    } else {
                        child.jjtAccept(this, data);
                    }
                }
                return data;

            case XParserTreeConstants.JJTCOMPCOMMENTCONSTRUCTOR:
                append("comment ");
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    SimpleNode child = node.getChild(i);
                    if (child.getId() == XParserTreeConstants.JJTLBRACE) {
                        append("{");
                        indent();
                        nl();
                    } else if (child.getId() == XParserTreeConstants.JJTRBRACE) {
                        outdent();
                        nl();
                        append("}");
                    } else {
                        child.jjtAccept(this, data);
                    }
                }
                return data;

            case XParserTreeConstants.JJTCOMPELEMCONSTRUCTOR:
                // element (EQName | '{' Expr '}') '{' ContentExpr? '}'
                append("element ");
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    SimpleNode child = node.getChild(i);
                    if (child.getId() == XParserTreeConstants.JJTLBRACE) {
                        append("{");
                        indent();
                        nl();
                    } else if (child.getId() == XParserTreeConstants.JJTRBRACE) {
                        outdent();
                        nl();
                        append("}");
                    } else {
                        child.jjtAccept(this, data);
                        // Space between name part and content brace
                        if (i < node.jjtGetNumChildren() - 1)
                            append(" ");
                    }
                }
                return data;

            case XParserTreeConstants.JJTCOMPATTRCONSTRUCTOR:
                // attribute (EQName | '{' Expr '}') '{' Expr? '}'
                append("attribute ");
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    SimpleNode child = node.getChild(i);
                    if (child.getId() == XParserTreeConstants.JJTLBRACE) {
                        append("{");
                        indent();
                        nl();
                    } else if (child.getId() == XParserTreeConstants.JJTRBRACE) {
                        outdent();
                        nl();
                        append("}");
                    } else {
                        child.jjtAccept(this, data);
                        if (i < node.jjtGetNumChildren() - 1)
                            append(" ");
                    }
                }
                return data;

            case XParserTreeConstants.JJTCOMPNAMESPACECONSTRUCTOR:
                // namespace (NCName | '{' Expr '}') '{' Expr? '}'
                append("namespace ");
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    SimpleNode child = node.getChild(i);
                    if (child.getId() == XParserTreeConstants.JJTLBRACE) {
                        append("{");
                        indent();
                        nl();
                    } else if (child.getId() == XParserTreeConstants.JJTRBRACE) {
                        outdent();
                        nl();
                        append("}");
                    } else {
                        child.jjtAccept(this, data);
                        if (i < node.jjtGetNumChildren() - 1)
                            append(" ");
                    }
                }
                return data;

            case XParserTreeConstants.JJTCOMPPICONSTRUCTOR:
                // processing-instruction (NCName | '{' Expr '}') '{' Expr? '}'
                append("processing-instruction ");
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    SimpleNode child = node.getChild(i);
                    if (child.getId() == XParserTreeConstants.JJTLBRACE) {
                        append("{");
                        indent();
                        nl();
                    } else if (child.getId() == XParserTreeConstants.JJTRBRACE) {
                        outdent();
                        nl();
                        append("}");
                    } else {
                        child.jjtAccept(this, data);
                        if (i < node.jjtGetNumChildren() - 1)
                            append(" ");
                    }
                }
                return data;

            case XParserTreeConstants.JJTVARNAME:
                append("$");
                node.childrenAccept(this, data);
                return data;

            case XParserTreeConstants.JJTQNAME:
            case XParserTreeConstants.JJTNCNAME:
            case XParserTreeConstants.JJTFUNCTIONQNAME:
                if (node.getValue() != null) {
                    append(node.getValue());
                } else {
                    node.childrenAccept(this, data);
                }
                return data;

            // FLWOR clauses
            case XParserTreeConstants.JJTFLWOREXPR11:
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    if (i == 1)
                        indent();
                    node.getChild(i).jjtAccept(this, data);
                }
                if (node.jjtGetNumChildren() > 1)
                    outdent();
                return data;

            case XParserTreeConstants.JJTFORCLAUSE:
                nl();
                append("for ");
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    if (i > 0) {
                        append(", ");
                    }
                    node.getChild(i).jjtAccept(this, data);
                }
                return data;

            case XParserTreeConstants.JJTFORBINDING:
                node.getChild(0).jjtAccept(this, data);
                for (int i = 1; i < node.jjtGetNumChildren() - 1; i++) {
                    node.getChild(i).jjtAccept(this, data);
                }
                append(" in ");
                indent();
                node.getChild(node.jjtGetNumChildren() - 1).jjtAccept(this, data);
                outdent();
                return data;

            case XParserTreeConstants.JJTLETCLAUSE:
                nl();
                append("let ");
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    if (i > 0) {
                        append(", ");
                    }
                    node.getChild(i).jjtAccept(this, data);
                }
                return data;

            case XParserTreeConstants.JJTLETBINDING:
                node.getChild(0).jjtAccept(this, data);
                for (int i = 1; i < node.jjtGetNumChildren() - 1; i++) {
                    node.getChild(i).jjtAccept(this, data);
                }
                append(" := ");
                indent();
                node.getChild(node.jjtGetNumChildren() - 1).jjtAccept(this, data);
                outdent();
                return data;

            case XParserTreeConstants.JJTPOSITIONALVAR:
                append(" at ");
                if (node.jjtGetNumChildren() > 0) {
                    node.getChild(0).jjtAccept(this, data);
                }
                return data;

            case XParserTreeConstants.JJTSWITCHEXPR:
                // switch ( Expr ) (SwitchCaseClause)+ "default" "return" ExprSingle
                append("switch(");
                node.getChild(0).jjtAccept(this, data); // Expr
                append(")");
                indent();
                for (int i = 1; i < node.jjtGetNumChildren() - 1; i++) {
                    nl();
                    node.getChild(i).jjtAccept(this, data); // SwitchCaseClauses
                }
                nl();
                append("default return");
                indent();
                nl();
                node.getChild(node.jjtGetNumChildren() - 1).jjtAccept(this, data);
                outdent();
                outdent();
                return data;

            case XParserTreeConstants.JJTSWITCHCASECLAUSE:
                // (case SwitchCaseOperand)+ "return" ExprSingle
                // children: all-but-last are SwitchCaseOperand, last is the return ExprSingle
                for (int i = 0; i < node.jjtGetNumChildren() - 1; i++) {
                    if (i > 0)
                        nl();
                    append("case ");
                    node.getChild(i).jjtAccept(this, data);
                }
                nl();
                append("return");
                indent();
                nl();
                node.getChild(node.jjtGetNumChildren() - 1).jjtAccept(this, data);
                outdent();
                return data;

            case XParserTreeConstants.JJTSWITCHCASEOPERAND:
                node.childrenAccept(this, data);
                return data;

            case XParserTreeConstants.JJTTYPESWITCHEXPR:
                // typeswitch ( Expr ) (CaseClause)+ "default" ["$" VarName] "return" ExprSingle
                // Children: Expr, CaseClause*, [VarName,] ExprSingle (default)
                append("typeswitch (");
                node.getChild(0).jjtAccept(this, data); // operand Expr
                append(")");
                indent();
                for (int i = 1; i < node.jjtGetNumChildren(); i++) {
                    SimpleNode child = node.getChild(i);
                    if (child.getId() == XParserTreeConstants.JJTCASECLAUSE) {
                        nl();
                        child.jjtAccept(this, data);
                    } else {
                        // Default clause: last child is the default ExprSingle.
                        // If there's a VarName before it, the child before the last is VarName.
                        // Walk to find the last child (ExprSingle) and the optional VarName.
                        // Simpler: the last non-CaseClause children are [VarName,] ExprSingle.
                        nl();
                        append("default");
                        if (child.getId() == XParserTreeConstants.JJTVARNAME) {
                            append(" $");
                            child.childrenAccept(this, data);
                            i++;
                            child = node.getChild(i);
                        }
                        append(" return");
                        indent();
                        nl();
                        child.jjtAccept(this, data);
                        outdent();
                        break;
                    }
                }
                outdent();
                return data;

            case XParserTreeConstants.JJTCASECLAUSE:
                // "case" ["$" VarName "as"] SequenceTypeUnion "return" ExprSingle
                append("case ");
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    SimpleNode child = node.getChild(i);
                    if (child.getId() == XParserTreeConstants.JJTVARNAME) {
                        child.jjtAccept(this, data); // emits "$name"
                        append(" as ");
                    } else if (child.getId() == XParserTreeConstants.JJTSEQUENCETYPEUNION) {
                        child.jjtAccept(this, data);
                        append(" return");
                        indent();
                        nl();
                    } else {
                        // ExprSingle (the return value)
                        child.jjtAccept(this, data);
                        outdent();
                    }
                }
                return data;

            case XParserTreeConstants.JJTSEQUENCETYPEUNION:
                // SequenceType ("|" SequenceType)*
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    if (i > 0)
                        append(" | ");
                    node.getChild(i).jjtAccept(this, data);
                }
                return data;

            case XParserTreeConstants.JJTWHERECLAUSE:
                nl();
                append("where ");
                indent();
                node.childrenAccept(this, data);
                outdent();
                return data;

            case XParserTreeConstants.JJTORDERBYCLAUSE:
                nl();
                append("order by ");
                indent();
                node.childrenAccept(this, data); // visits OrderSpecList
                outdent();
                return data;

            case XParserTreeConstants.JJTORDERSPECLIST:
                // Children: [OrderSpec, OrderSpec, ...] — commas are not AST nodes
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    if (i > 0)
                        append(", ");
                    node.getChild(i).jjtAccept(this, data);
                }
                return data;

            case XParserTreeConstants.JJTRETURNCLAUSE:
                nl();
                append("return");
                indent();
                nl();
                node.childrenAccept(this, data);
                outdent();
                return data;

            case XParserTreeConstants.JJTQUANTIFIEDEXPR: {
                // (some|every) $var [as Type] in expr (, $var [as Type] in expr)* satisfies
                // expr
                // node.getValue() = "some" or "every"
                append(node.getValue()); // "some" or "every"
                append(" ");
                int qi = 0;
                // First binding: VarName [TypeDeclaration] in ExprSingle
                node.getChild(qi).jjtAccept(this, data); // VarName (emits "$name")
                qi++;
                if (qi < node.jjtGetNumChildren()
                        && node.getChild(qi).getId() == XParserTreeConstants.JJTTYPEDECLARATION) {
                    node.getChild(qi).jjtAccept(this, data);
                    qi++;
                }
                append(" in ");
                node.getChild(qi).jjtAccept(this, data); // first ExprSingle (the sequence)
                qi++;
                // Additional bindings (comma-separated)
                // Structure: [VarName, (Type?), Expr, VarName, (Type?), Expr, ...,
                // SatisfiesExpr]
                while (qi < node.jjtGetNumChildren() - 1) {
                    append(", ");
                    node.getChild(qi).jjtAccept(this, data); // VarName (emits "$name")
                    qi++;
                    if (qi < node.jjtGetNumChildren() - 1
                            && node.getChild(qi).getId() == XParserTreeConstants.JJTTYPEDECLARATION) {
                        node.getChild(qi).jjtAccept(this, data);
                        qi++;
                    }
                    append(" in ");
                    node.getChild(qi).jjtAccept(this, data);
                    qi++;
                }
                nl();
                append("satisfies ");
                node.getChild(qi).jjtAccept(this, data); // satisfies expression
                return data;
            }

            case XParserTreeConstants.JJTIFEXPR:
                nl();
                append("if (");
                node.getChild(0).jjtAccept(this, data);
                append(") then");

                indent();
                nl();
                // Same-line comments (e.g. `then (: comment :)`) have beginLine equal to
                // the `then` line. currentSourceLine is also that line so nl() won't flush
                // them. Use firstChildLine(thenChild) explicitly so we advance the threshold
                // to the expression's first line, which is > the comment's line.
                emitPendingComments(firstChildLine(node.getChild(1)));
                node.getChild(1).jjtAccept(this, data);
                outdent();

                nl();
                append("else");

                indent();
                nl();
                if (node.jjtGetNumChildren() > 2) {
                    emitPendingComments(firstChildLine(node.getChild(2)));
                    node.getChild(2).jjtAccept(this, data);
                }
                outdent();
                return data;

            // Function call and arguments
            case XParserTreeConstants.JJTFUNCTIONCALL:
                node.getChild(0).jjtAccept(this, data); // Name
                if (node.jjtGetNumChildren() > 1) {
                    node.getChild(1).jjtAccept(this, data); // ArgumentList
                }
                return data;

            case XParserTreeConstants.JJTARGUMENTLIST:
                List<String> argStrings = new ArrayList<>();
                int totalLen = 0;
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    String formattedArg = formatSubTree(node.getChild(i));
                    argStrings.add(formattedArg);
                    // Use the length of the first line for the line-length check
                    int firstLineEnd = formattedArg.indexOf('\n');
                    totalLen += firstLineEnd >= 0 ? firstLineEnd : formattedArg.length();
                }

                append("(");
                // Expand if total first-line content + current offset would exceed the limit,
                // or if any argument is itself multi-line (already expanded)
                boolean anyMultiLine = argStrings.stream().anyMatch(s -> s.contains("\n"));
                if ((lineOffset + totalLen + 2 * Math.max(argStrings.size() - 1, 0) > maxLineLength
                        || anyMultiLine) && !argStrings.isEmpty()) {
                    indent();
                    for (int i = 0; i < argStrings.size(); i++) {
                        nl();
                        append(reindent(argStrings.get(i)));
                        if (i < argStrings.size() - 1)
                            append(",");
                    }
                    outdent();
                    nl();
                } else {
                    for (int i = 0; i < argStrings.size(); i++) {
                        if (i > 0)
                            append(", ");
                        append(argStrings.get(i));
                    }
                }
                append(")");
                return data;

            case XParserTreeConstants.JJTPARENTHESIZEDEXPR:
                append("(");
                if (node.jjtGetNumChildren() > 0) {
                    node.childrenAccept(this, data);
                }
                append(")");
                return data;

            case XParserTreeConstants.JJTEXPR:
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    if (i > 0)
                        append(", ");
                    node.getChild(i).jjtAccept(this, data);
                }
                return data;

            case XParserTreeConstants.JJTRANGEEXPR:
                if (node.jjtGetNumChildren() == 2) {
                    node.getChild(0).jjtAccept(this, data);
                    append(" to ");
                    node.getChild(1).jjtAccept(this, data);
                    return data;
                }
                break;

            case XParserTreeConstants.JJTADDITIVEEXPR:
            case XParserTreeConstants.JJTMULTIPLICATIVEEXPR:
            case XParserTreeConstants.JJTCOMPARISONEXPR:
            case XParserTreeConstants.JJTANDEXPR:
            case XParserTreeConstants.JJTOREXPR:
            case XParserTreeConstants.JJTSTRINGCONCATEXPR:
            case XParserTreeConstants.JJTUNIONEXPR:
            case XParserTreeConstants.JJTINTERSECTEXCEPTEXPR:
                if (node.jjtGetNumChildren() == 2) {
                    node.getChild(0).jjtAccept(this, data);
                    if (node.getValue() != null) {
                        append(" ");
                        append(node.getValue());
                        append(" ");
                    } else {
                        // Fallback, should not happen if value is populated
                        append(" ");
                    }
                    node.getChild(1).jjtAccept(this, data);
                    return data;
                }
                break;

            case XParserTreeConstants.JJTANNOTATEDDECL:
                // blankLine() bypasses nl() so the separator appears BEFORE any
                // pending comment; the comment itself is then flushed by the first
                // nl() call inside append("declare ...").
                if (output.length() > 0) {
                    blankLine();
                }
                append("declare ");
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    node.getChild(i).jjtAccept(this, data);
                }
                append(";");
                nl();
                return data;

            case XParserTreeConstants.JJTOPTIONDECL:
                nl();
                append("declare option ");
                node.getChild(0).jjtAccept(this, data);
                append(" ");
                node.getChild(1).jjtAccept(this, data);
                append(";");
                nl();
                return data;

            case XParserTreeConstants.JJTSEQUENCETYPE:
                if ("empty-sequence".equals(node.getValue())) {
                    append("empty-sequence()");
                } else {
                    // ItemType [OccurrenceIndicator]
                    node.childrenAccept(this, data);
                }
                return data;

            case XParserTreeConstants.JJTTYPEDECLARATION:
                append(" as ");
                node.childrenAccept(this, data);
                return data;

            case XParserTreeConstants.JJTVARDECL:
                if (extractSource(node).trim().startsWith("private")
                        || (node.getValue() != null && node.getValue().equals("private"))) {
                    append("private variable ");
                } else {
                    append("variable ");
                }
                int paramIdx = 0;
                node.getChild(paramIdx).jjtAccept(this, data); // VarName
                paramIdx++;

                if (paramIdx < node.jjtGetNumChildren()
                        && node.getChild(paramIdx).getId() == XParserTreeConstants.JJTTYPEDECLARATION) {
                    node.getChild(paramIdx).jjtAccept(this, data);
                    paramIdx++;
                }

                if (paramIdx < node.jjtGetNumChildren()
                        && node.getChild(paramIdx).getId() == XParserTreeConstants.JJTVARVALUE) {
                    append(" := ");
                    node.getChild(paramIdx).jjtAccept(this, data);
                } else if (paramIdx < node.jjtGetNumChildren()
                        && node.getChild(paramIdx).getId() == XParserTreeConstants.JJTEXTERNAL) {
                    append(" external");
                    paramIdx++;
                    // Optional default value: external := <expr>
                    if (paramIdx < node.jjtGetNumChildren()
                            && node.getChild(paramIdx).getId() == XParserTreeConstants.JJTVARDEFAULTVALUE) {
                        append(" := ");
                        node.getChild(paramIdx).jjtAccept(this, data);
                    }
                }
                return data;

            case XParserTreeConstants.JJTFUNCTIONDECL:
                if (extractSource(node).trim().startsWith("private")) {
                    append("private function ");
                } else {
                    append("function ");
                }
                node.getChild(0).jjtAccept(this, data); // name

                boolean hasParamList = false;
                for (int i = 1; i < node.jjtGetNumChildren(); i++) {
                    if (node.getChild(i).getId() == XParserTreeConstants.JJTPARAMLIST) {
                        hasParamList = true;
                        break;
                    }
                }
                if (!hasParamList) {
                    append("()");
                }

                for (int i = 1; i < node.jjtGetNumChildren(); i++) {
                    SimpleNode fdChild = node.getChild(i);
                    int fdId = fdChild.getId();
                    if (fdId == XParserTreeConstants.JJTSEQUENCETYPE) {
                        append(" as ");
                    } else if (fdId == XParserTreeConstants.JJTEXTERNAL) {
                        append(" "); // space before 'external'
                    }
                    fdChild.jjtAccept(this, data);
                }
                return data;

            case XParserTreeConstants.JJTFUNCTIONBODY:
                space();
                node.childrenAccept(this, data);
                return data;

            case XParserTreeConstants.JJTANYFUNCTIONTEST:
                append("function(*)");
                return data;

            case XParserTreeConstants.JJTITEMTYPE:
                if ("item".equals(node.getValue())) {
                    append("item()");
                } else {
                    if (node.getValue() != null)
                        append(node.getValue());
                    node.childrenAccept(this, data);
                }
                return data;

            case XParserTreeConstants.JJTTYPEDFUNCTIONTEST:
                append("function(");
                for (int i = 0; i < node.jjtGetNumChildren() - 1; i++) {
                    if (i > 0) {
                        append(", ");
                    }
                    node.getChild(i).jjtAccept(this, data);
                }
                append(") as ");
                node.getChild(node.jjtGetNumChildren() - 1).jjtAccept(this, data); // Return type
                return data;

            case XParserTreeConstants.JJTINLINEFUNCTIONEXPR:
                // Preceding annotations (if any)
                int inlineChildIdx = 0;
                while (inlineChildIdx < node.jjtGetNumChildren()
                        && node.getChild(inlineChildIdx).getId() == XParserTreeConstants.JJTANNOTATION) {
                    node.getChild(inlineChildIdx).jjtAccept(this, data);
                    space();
                    inlineChildIdx++;
                }
                append("function");

                boolean hasInlineParamList = false;
                if (inlineChildIdx < node.jjtGetNumChildren()
                        && node.getChild(inlineChildIdx).getId() == XParserTreeConstants.JJTPARAMLIST) {
                    hasInlineParamList = true;
                    // Param nodes inside ParamList should print correctly (it includes parenthesis)
                    node.getChild(inlineChildIdx).jjtAccept(this, data);
                    inlineChildIdx++;
                }
                if (!hasInlineParamList) {
                    append("()");
                }

                if (inlineChildIdx < node.jjtGetNumChildren()
                        && node.getChild(inlineChildIdx).getId() == XParserTreeConstants.JJTSEQUENCETYPE) {
                    append(" as ");
                    node.getChild(inlineChildIdx).jjtAccept(this, data);
                    inlineChildIdx++;
                }

                if (inlineChildIdx < node.jjtGetNumChildren()) {
                    node.getChild(inlineChildIdx).jjtAccept(this, data); // FunctionBody
                }
                return data;

            case XParserTreeConstants.JJTNAMEDFUNCTIONREF:
                // FunctionEQName "#" IntegerLiteral
                // Children: [FunctionQName, IntegerLiteral]
                node.getChild(0).jjtAccept(this, data); // FunctionQName
                append("#");
                node.getChild(1).jjtAccept(this, data); // arity (IntegerLiteral)
                return data;

            case XParserTreeConstants.JJTBOOLEANNODECONSTRUCTOR:
                // boolean-node { expr }
                append("boolean-node ");
                node.childrenAccept(this, data);
                return data;

            case XParserTreeConstants.JJTBINARYNODECONSTRUCTOR:
                // binary() { expr }
                append("binary ");
                node.childrenAccept(this, data);
                return data;

            case XParserTreeConstants.JJTNUMBERNODECONSTRUCTOR:
                // number-node { expr }
                append("number-node ");
                node.childrenAccept(this, data);
                return data;

            case XParserTreeConstants.JJTENCLOSEDEXPR:
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    SimpleNode child = node.getChild(i);
                    if (child.getId() == XParserTreeConstants.JJTLBRACE) {
                        append("{");
                        indent();
                        nl();
                    } else if (child.getId() == XParserTreeConstants.JJTRBRACE) {
                        outdent();
                        emitPendingComments(firstChildLine(child));
                        nl();
                        append("}");
                    } else {
                        child.jjtAccept(this, data);
                    }
                }
                return data;

            case XParserTreeConstants.JJTPARAMLIST:
                append("(");
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    if (i > 0)
                        append(", ");
                    node.getChild(i).jjtAccept(this, data);
                }
                append(")");
                return data;

            case XParserTreeConstants.JJTVERSIONDECL:
                emitPendingComments(firstChildLine(node));
                append("xquery version ");
                if (node.jjtGetNumChildren() > 0) {
                    node.getChild(0).jjtAccept(this, data); // version string
                }
                // Optional: encoding "utf-8" (second StringLiteral child, before Separator)
                if (node.jjtGetNumChildren() > 1
                        && node.getChild(1).getId() == XParserTreeConstants.JJTSTRINGLITERAL) {
                    append(" encoding ");
                    node.getChild(1).jjtAccept(this, data);
                }
                append(";");
                nl();
                return data;

            case XParserTreeConstants.JJTNAMESPACEDECL:
                emitPendingComments(firstChildLine(node));
                append("declare namespace ");
                node.getChild(0).jjtAccept(this, data);
                append(" = ");
                node.getChild(1).jjtAccept(this, data);
                append(";");
                nl();
                return data;

            case XParserTreeConstants.JJTDEFAULTNAMESPACEDECL:
                // declare default (element|function) namespace "uri";
                // node.getValue() is "element" or "function"
                emitPendingComments(firstChildLine(node));
                append("declare default ");
                append(node.getValue()); // "element" or "function"
                append(" namespace ");
                node.getChild(0).jjtAccept(this, data); // URILiteral
                append(";");
                nl();
                return data;

            case XParserTreeConstants.JJTDEFAULTCOLLATIONDECL:
                // declare default collation "uri";
                emitPendingComments(firstChildLine(node));
                append("declare default collation ");
                node.getChild(0).jjtAccept(this, data); // URILiteral
                append(";");
                nl();
                return data;

            case XParserTreeConstants.JJTANNOTATION:
                // %QName[(Literal, Literal, ...)]
                append("%");
                node.getChild(0).jjtAccept(this, data); // EQName
                if (node.jjtGetNumChildren() > 1) {
                    append("(");
                    for (int i = 1; i < node.jjtGetNumChildren(); i++) {
                        if (i > 1)
                            append(", ");
                        node.getChild(i).jjtAccept(this, data);
                    }
                    append(")");
                }
                return data;

            case XParserTreeConstants.JJTMODULEIMPORT:
                emitPendingComments(firstChildLine(node));
                append("import module ");
                int childIdx = 0;
                if (node.getChild(childIdx).getId() == XParserTreeConstants.JJTNCNAME) {
                    append("namespace ");
                    node.getChild(childIdx).jjtAccept(this, data);
                    append(" = ");
                    childIdx++;
                }
                node.getChild(childIdx).jjtAccept(this, data); // URI
                childIdx++;
                if (childIdx < node.jjtGetNumChildren()) {
                    append(" at ");
                    for (int i = childIdx; i < node.jjtGetNumChildren(); i++) {
                        if (i > childIdx)
                            append(", ");
                        node.getChild(i).jjtAccept(this, data);
                    }
                }
                append(";");
                nl();
                return data;

            case XParserTreeConstants.JJTSCHEMAIMPORT: {
                // import schema [namespace prefix = ] "ns-uri" [at "loc" (, "loc")*];
                // Children: [SchemaPrefix?, URILiteral, URILiteral*]
                emitPendingComments(firstChildLine(node));
                append("import schema ");
                int siChildIdx = 0;
                if (siChildIdx < node.jjtGetNumChildren()
                        && node.getChild(siChildIdx).getId() == XParserTreeConstants.JJTSCHEMAPREFIX) {
                    node.getChild(siChildIdx).jjtAccept(this, data); // emits "namespace prefix =" or "namespace default
                                                                     // element"
                    siChildIdx++;
                }
                node.getChild(siChildIdx).jjtAccept(this, data); // namespace URI
                siChildIdx++;
                if (siChildIdx < node.jjtGetNumChildren()) {
                    append(" at ");
                    for (int i = siChildIdx; i < node.jjtGetNumChildren(); i++) {
                        if (i > siChildIdx)
                            append(", ");
                        node.getChild(i).jjtAccept(this, data);
                    }
                }
                append(";");
                nl();
                return data;
            }

            case XParserTreeConstants.JJTSCHEMAPREFIX: {
                // SchemaPrefix = "namespace" NCName "=" | "default" "element" "namespace"
                // Children: either [NCName] (namespace-prefix form) or [] (default element
                // form)
                if (node.jjtGetNumChildren() > 0) {
                    // "namespace prefix ="
                    append("namespace ");
                    node.getChild(0).jjtAccept(this, data); // NCName
                    append(" = ");
                } else {
                    // "default element namespace"
                    append("default element namespace ");
                }
                return data;
            }

            case XParserTreeConstants.JJTMODULEDECL:
                emitPendingComments(firstChildLine(node));
                append("module namespace ");
                node.getChild(0).jjtAccept(this, data);
                append(" = ");
                node.getChild(1).jjtAccept(this, data);
                append(";");
                nl();
                output.append("\n");
                lineOffset = 0;
                return data;

            case XParserTreeConstants.JJTSIMPLEMAPEXPR:
                for (int i = 0; i < node.jjtGetNumChildren(); i++) {
                    if (i > 0)
                        append(" ! ");
                    node.getChild(i).jjtAccept(this, data);
                }
                return data;

            case XParserTreeConstants.JJTINSTANCEOFEXPR:
                node.getChild(0).jjtAccept(this, data);
                append(" instance of ");
                node.getChild(1).jjtAccept(this, data);
                return data;

            case XParserTreeConstants.JJTTREATEXPR:
                node.getChild(0).jjtAccept(this, data);
                append(" treat as ");
                node.getChild(1).jjtAccept(this, data);
                return data;

            case XParserTreeConstants.JJTCASTABLEEXPR:
                node.getChild(0).jjtAccept(this, data);
                append(" castable as ");
                node.getChild(1).jjtAccept(this, data);
                return data;

            case XParserTreeConstants.JJTCASTEXPR:
                node.getChild(0).jjtAccept(this, data);
                append(" cast as ");
                node.getChild(1).jjtAccept(this, data);
                return data;

            case XParserTreeConstants.JJTVALIDATEEXPR: {
                // validate [lax|strict|type TypeName] { Expr }
                // Children: [ValidationMode? (or TypeName?), Lbrace, Expr, Rbrace]
                append("validate");
                int vi = 0;
                if (vi < node.jjtGetNumChildren()
                        && node.getChild(vi).getId() == XParserTreeConstants.JJTVALIDATIONMODE) {
                    append(" ");
                    node.getChild(vi).jjtAccept(this, data); // "lax" or "strict"
                    vi++;
                } else if (vi < node.jjtGetNumChildren()
                        && node.getChild(vi).getId() != XParserTreeConstants.JJTLBRACE) {
                    // "type TypeName" form
                    append(" type ");
                    node.getChild(vi).jjtAccept(this, data); // TypeName
                    vi++;
                }
                // now vi points at Lbrace or content
                for (int i = vi; i < node.jjtGetNumChildren(); i++) {
                    SimpleNode child = node.getChild(i);
                    if (child.getId() == XParserTreeConstants.JJTLBRACE) {
                        append("{");
                        indent();
                        nl();
                    } else if (child.getId() == XParserTreeConstants.JJTRBRACE) {
                        outdent();
                        nl();
                        append("}");
                    } else {
                        child.jjtAccept(this, data);
                    }
                }
                return data;
            }

            default:
                if (node.getValue() != null) {
                    append(node.getValue());
                } else {
                    node.childrenAccept(this, data);
                }
                return data;
        }

        return super.visit(node, data);
    }
}
