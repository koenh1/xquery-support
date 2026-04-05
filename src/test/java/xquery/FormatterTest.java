package xquery;

import org.junit.Test;
import org.w3c.xq30.XParseTree;
import org.w3c.xq30.SimpleNode;
import org.w3c.xq30.format.XQueryFormatter;
import org.w3c.xq30.format.XsltFormatter;

import static org.junit.Assert.*;

/**
 * Tests for XQuery and XSLT formatting.
 */
public class FormatterTest {

    private String formatAndAssertAst(String input) {
        return formatAndAssertAst(input, 2, false);
    }

    private String formatAndAssertAst(String input, int tabSize, boolean insertSpaces) {
        String formatted = XQueryFormatter.format(input, tabSize, insertSpaces);
        System.out.println(formatted);
        try {
            SimpleNode expectedAst = (SimpleNode) new XParseTree().parseModule("test", input);
            SimpleNode actualAst = (SimpleNode) new XParseTree().parseModule("test", formatted);
            assertAstEquals(expectedAst, actualAst);
        } catch (Throwable t) {
            fail("failed on " + input + " : " + t.getMessage());
        }
        return formatted;
    }

    private void assertAstEquals(SimpleNode expected, SimpleNode actual) {
        assertEquals("AST node type mismatch", expected.getId(), actual.getId());
        String ext = expected.getValue() == null ? "" : expected.getValue().trim();
        String act = actual.getValue() == null ? "" : actual.getValue().trim();
        assertEquals("AST node value mismatch for " + expected.toString(), ext, act);
        assertEquals("AST children count mismatch for " + expected.toString(),
                expected.jjtGetNumChildren(), actual.jjtGetNumChildren());
        for (int i = 0; i < expected.jjtGetNumChildren(); i++) {
            assertAstEquals(expected.getChild(i), actual.getChild(i));
        }
    }

    // -----------------------------------------------------------------------
    // XQuery formatting — basic expressions
    // -----------------------------------------------------------------------

    @Test
    public void testFormatSimpleExpression() {
        String result = formatAndAssertAst("1 + 2");
        assertNotNull(result);
        assertTrue("Should contain '1 + 2'", result.contains("1 + 2"));
    }

    @Test
    public void testFormatPreservesStringLiterals() {
        String result = formatAndAssertAst("\"hello world\"");
        assertTrue("Should preserve string literal", result.contains("\"hello world\""));
    }

    @Test
    public void testAxis() {
        String result1 = formatAndAssertAst("$node/descendant-or-self::x");
        assertNotNull(result1);
        String result = formatAndAssertAst("for $ns in $node/namespace::* return $ns");
        assertNotNull(result);
    }

    @Test
    public void testConstructors() {
        String result = formatAndAssertAst("document { text {$text || $x} } ");
        assertNotNull(result);
        String result1 = formatAndAssertAst("document { element x { attribute v {1},text {$text || $x} } } ");
        assertNotNull(result1);
    }

    @Test
    public void testFormatInvalidXQueryDoesNotCrash() {
        String input = "this is not valid xquery {{{}}}}}}";
        String result = XQueryFormatter.format(input);
        // Should not throw — either returns reformatted or partial result
        assertNotNull("Should not return null for invalid input", result);
    }

    // -----------------------------------------------------------------------
    // XQuery formatting — version declaration
    // -----------------------------------------------------------------------

    @Test
    public void testFormatVersionDecl() {
        String result = formatAndAssertAst("xquery version \"3.0\"; 1+2");
        assertTrue("Should start with 'xquery version'",
                result.startsWith("xquery version \"3.0\";"));
    }

    // -----------------------------------------------------------------------
    // XQuery formatting — FLWOR expressions
    // -----------------------------------------------------------------------

    @Test
    public void testFormatFlworOnOneLine() {
        String input = "let $x := 1 return $x";
        String result = formatAndAssertAst(input);
        assertTrue("'let' should be present", result.contains("let"));
        assertTrue("'return' should be present", result.contains("return"));
        assertTrue("':=' should be preserved", result.contains(":="));
        assertTrue("'$x' should be preserved", result.contains("$x"));
    }

    @Test
    public void testFormatForFlwor() {
        String input = "for $x in (1,2,3) return $x * 2";
        String result = formatAndAssertAst(input);
        assertTrue("Should contain 'for $x in'", result.contains("for $x in"));
        assertTrue("Should contain 'return'", result.contains("return"));
    }

    @Test
    public void testFormatNestedFlwor() {
        String input = "for $x in (1,2) let $y := $x * 2 where $y > 1 order by $y return $y";
        String result = formatAndAssertAst(input);
        assertTrue("Should contain 'for'", result.contains("for"));
        assertTrue("Should contain 'let'", result.contains("let"));
        assertTrue("Should contain 'where'", result.contains("where"));
        assertTrue("Should contain 'order by'", result.contains("order by"));
        assertTrue("Should contain 'return'", result.contains("return"));
    }

    // -----------------------------------------------------------------------
    // XQuery formatting — function declarations
    // -----------------------------------------------------------------------

    @Test
    public void testFormatFunctionDecl() {
        String input = "declare function local:foo($x as xs:integer) as xs:string { string($x) }; 0";
        String result = formatAndAssertAst(input);
        assertTrue("Should contain 'declare function'",
                result.contains("declare function"));
        assertTrue("Should contain opening brace", result.contains("{"));
        assertTrue("Should contain closing brace", result.contains("}"));
    }

    @Test
    public void testFormatFunctionBody() {
        String input = "declare function local:add($a, $b) { $a + $b }; local:add(1, 2)";
        String result = formatAndAssertAst(input);
        assertTrue("Should contain function declaration", result.contains("declare function"));
        assertTrue("Should contain '$a + $b'", result.contains("$a + $b"));
    }

    // -----------------------------------------------------------------------
    // XQuery formatting — if/then/else
    // -----------------------------------------------------------------------

    @Test
    public void testFormatIfThenElse() {
        String input = "if (1 = 1) then 'yes' else 'no'";
        String result = formatAndAssertAst(input);
        assertTrue("Should contain 'if'", result.contains("if"));
        assertTrue("Should contain 'then'", result.contains("then"));
        assertTrue("Should contain 'else'", result.contains("else"));
    }

    // -----------------------------------------------------------------------
    // XQuery formatting — namespaces and imports
    // -----------------------------------------------------------------------

    @Test
    public void testFormatNamespaceDecl() {
        String input = "declare namespace foo = \"http://example.com\"; 1";
        String result = formatAndAssertAst(input);
        assertTrue("Should contain namespace declaration",
                result.contains("declare namespace foo"));
    }

    @Test
    public void testFormatModuleImport() {
        String input = "import module namespace m = \"http://example.com\" at \"/lib/m.xqy\"; 1";
        String result = formatAndAssertAst(input);
        assertTrue("Should contain import", result.contains("import module namespace"));
    }

    // -----------------------------------------------------------------------
    // XQuery formatting — braces and indentation
    // -----------------------------------------------------------------------

    @Test
    public void testFormatBracesOnSameLine() {
        String input = "declare function local:test() { 42 }; 1";
        String result = formatAndAssertAst(input);
        // Opening brace should be on the same line as declare
        String[] lines = result.split("\n");
        boolean foundBraceOnDeclLine = false;
        for (String line : lines) {
            if (line.contains("declare") && line.contains("{")) {
                foundBraceOnDeclLine = true;
            }
        }
        assertTrue("Opening brace should be on same line as function declaration",
                foundBraceOnDeclLine);
    }

    @Test
    public void testFormatIndentWithSpaces() {
        String input = "declare function local:test() { 42 }; 1";
        String result = formatAndAssertAst(input, 4, true);
        // Should use 4-space indent inside function body
        assertNotNull(result);
    }

    @Test
    public void testFormatIndentWithTabs() {
        String input = "declare function local:test() { 42 }; 1";
        String result = formatAndAssertAst(input, 1, false);
        assertNotNull(result);
    }

    // -----------------------------------------------------------------------
    // XQuery formatting — token preservation
    // -----------------------------------------------------------------------

    @Test
    public void testFormatPreservesDollarSign() {
        String input = "let $x := 1 return $x";
        String result = formatAndAssertAst(input);
        assertTrue("Dollar signs should be preserved", result.contains("$x"));
    }

    @Test
    public void testFormatPreservesOperators() {
        String input = "1 + 2 - 3 * 4 div 5";
        String result = formatAndAssertAst(input);
        assertTrue("Should contain '+'", result.contains("+"));
        assertTrue("Should contain '-'", result.contains("-"));
        assertTrue("Should contain '*'", result.contains("*"));
        assertTrue("Should contain 'div'", result.contains("div"));
    }

    @Test
    public void testFormatPreservesBindingOperator() {
        String input = "let $x := 42 return $x";
        String result = formatAndAssertAst(input);
        assertTrue("Should preserve ':='", result.contains(":="));
    }

    @Test
    public void testFormatPreservesCommas() {
        String input = "(1, 2, 3)";
        String result = formatAndAssertAst(input);
        assertTrue("Should contain commas", result.contains(","));
    }

    // -----------------------------------------------------------------------
    // XQuery formatting — idempotency
    // -----------------------------------------------------------------------

    @Test
    public void testFormatIdempotentSimple() {
        String input = "let $x := 1 return $x";
        String first = formatAndAssertAst(input);
        String second = formatAndAssertAst(first);
        assertEquals("Formatting should be idempotent", first, second);
    }

    @Test
    public void testFormatIdempotentFunction() {
        String input = "declare function local:foo($x) { $x * 2 }; local:foo(21)";
        String first = formatAndAssertAst(input);
        String second = formatAndAssertAst(first);
        assertEquals("Formatting should be idempotent", first, second);
    }

    @Test
    public void testFormatIdempotentVersionDecl() {
        String input = "xquery version \"3.0\"; declare namespace ns = \"http://example.com\"; 1 + 2";
        String first = formatAndAssertAst(input);
        String second = formatAndAssertAst(first);
        assertEquals("Formatting should be idempotent", first, second);
    }

    // -----------------------------------------------------------------------
    // XQuery formatting — semicolons
    // -----------------------------------------------------------------------

    @Test
    public void testFormatSemicolonAfterDeclarations() {
        String input = "declare namespace foo = \"urn:foo\"; declare namespace bar = \"urn:bar\"; 1";
        String result = formatAndAssertAst(input);
        assertTrue("Semicolons should be preserved",
                result.contains(";"));
    }

    // -----------------------------------------------------------------------
    // XSLT formatting — basic
    // -----------------------------------------------------------------------

    @Test
    public void testFormatXsltBasic() {
        String input = "<xsl:stylesheet xmlns:xsl=\"http://www.w3.org/1999/XSL/Transform\" version=\"2.0\">"
                + "<xsl:template match=\"/\"><root/></xsl:template>"
                + "</xsl:stylesheet>";
        String result = XsltFormatter.format(input);
        assertTrue("Should contain stylesheet", result.contains("xsl:stylesheet"));
        assertTrue("Should contain template", result.contains("xsl:template"));
        // Should be indented
        assertTrue("Template should be indented",
                result.contains("  <xsl:template"));
    }

    @Test
    public void testFormatXsltPreservesXslText() {
        String input = "<?xml version=\"1.0\"?>"
                + "<xsl:stylesheet xmlns:xsl=\"http://www.w3.org/1999/XSL/Transform\" version=\"2.0\">"
                + "<xsl:template match=\"/\">"
                + "<xsl:text>  preserve  spaces  </xsl:text>"
                + "</xsl:template>"
                + "</xsl:stylesheet>";
        String result = XsltFormatter.format(input);
        assertTrue("xsl:text content should be preserved exactly",
                result.contains("  preserve  spaces  "));
    }

    @Test
    public void testFormatXsltSelfClosesEmpty() {
        String input = "<xsl:stylesheet xmlns:xsl=\"http://www.w3.org/1999/XSL/Transform\" version=\"2.0\">"
                + "<xsl:output method=\"xml\" indent=\"yes\"/>"
                + "</xsl:stylesheet>";
        String result = XsltFormatter.format(input);
        assertTrue("Empty elements should self-close",
                result.contains("/>"));
    }

    @Test
    public void testFormatXsltIndentsNested() {
        String input = "<root><a><b><c>text</c></b></a></root>";
        String result = XsltFormatter.format(input);
        // Each level should be indented 2 more spaces
        assertTrue("Should contain 2-space indented 'a'",
                result.contains("  <a>"));
        assertTrue("Should contain 4-space indented 'b'",
                result.contains("    <b>"));
        assertTrue("Should contain 6-space indented 'c'",
                result.contains("      <c>"));
    }

    @Test
    public void testFormatXsltPreservesXmlDeclaration() {
        String input = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<root/>";
        String result = XsltFormatter.format(input);
        assertTrue("Should preserve XML declaration",
                result.startsWith("<?xml"));
    }

    @Test
    public void testFormatXsltInvalidXmlReturnsUnchanged() {
        String input = "<not closed XML>";
        String result = XsltFormatter.format(input);
        assertEquals("Invalid XML should return unchanged", input, result);
    }

    @Test
    public void testFormatXsltIdempotent() {
        String input = "<xsl:stylesheet xmlns:xsl=\"http://www.w3.org/1999/XSL/Transform\" version=\"2.0\">"
                + "<xsl:template match=\"/\"><div><p>text</p></div></xsl:template>"
                + "</xsl:stylesheet>";
        String first = XsltFormatter.format(input);
        String second = XsltFormatter.format(first);
        assertEquals("XSLT formatting should be idempotent", first, second);
    }

    // -----------------------------------------------------------------------
    // XSLT formatting — attributes
    // -----------------------------------------------------------------------

    @Test
    public void testFormatXsltInlineAttributes() {
        // 3 or fewer attributes should be on one line
        String input = "<root a=\"1\" b=\"2\" c=\"3\"/>";
        String result = XsltFormatter.format(input);
        // Should all be on one line
        String[] lines = result.trim().split("\n");
        boolean foundSingleLine = false;
        for (String line : lines) {
            if (line.contains("a=\"1\"") && line.contains("b=\"2\"") && line.contains("c=\"3\"")) {
                foundSingleLine = true;
            }
        }
        assertTrue("3 or fewer attributes should be on one line", foundSingleLine);
    }

    @Test
    public void testFormatXsltMultilineAttributes() {
        // More than 3 attributes should be split across lines
        String input = "<root a=\"1\" b=\"2\" c=\"3\" d=\"4\" e=\"5\"/>";
        String result = XsltFormatter.format(input);
        // Attributes should be on separate lines
        long attrLines = result.lines()
                .filter(l -> l.contains("=\""))
                .count();
        assertTrue("More than 3 attributes should be split across lines", attrLines > 1);
    }

    // -----------------------------------------------------------------------
    // XSLT formatting — comments
    // -----------------------------------------------------------------------

    @Test
    public void testFormatXsltPreservesComments() {
        String input = "<root><!-- a comment --><child/></root>";
        String result = XsltFormatter.format(input);
        assertTrue("Comments should be preserved", result.contains("<!-- a comment -->"));
    }

    // -----------------------------------------------------------------------
    // Custom indent sizes
    // -----------------------------------------------------------------------

    @Test
    public void testFormatXslt4SpaceIndent() {
        String input = "<root><child/></root>";
        String result = XsltFormatter.format(input, 4);
        assertTrue("Should use 4-space indent",
                result.contains("    <child"));
    }
}
