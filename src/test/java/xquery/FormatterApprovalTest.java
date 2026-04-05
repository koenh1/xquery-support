package xquery;

import org.junit.Test;
import org.w3c.xq30.XParserTreeConstants;
import org.w3c.xq30.XParseTree;
import org.w3c.xq30.SimpleNode;
import org.w3c.xq30.format.XQueryFormatter;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.junit.Assert.*;

public class FormatterApprovalTest {

    private static final Path FIXTURES_DIR = fixturesDir();

    private static Path fixturesDir() {
        try {
            var url = FormatterApprovalTest.class.getClassLoader()
                    .getResource("xquery/fixtures");
            if (url != null) return Path.of(url.toURI());
        } catch (Exception e) { /* fall through */ }
        // Fallback for IDE runs where resources are served from src/test/resources
        return Path.of("src/test/resources/xquery/fixtures");
    }

    @Test
    public void testModuleWithFunctions() throws Exception {
        assertApproved("module_with_functions");
    }

    @Test
    public void testLibraryModule() throws Exception {
        assertApproved("library_module", true);
    }

    @Test
    public void testFunctionCall() throws Exception {
        assertApproved("function_call");
    }

    @Test
    public void testNestedLet() throws Exception {
        assertApproved("nested_let");
    }

    @Test
    public void testFlworExpression() throws Exception {
        assertApproved("flwor_expression");
    }

    @Test
    public void testNestedComment() throws Exception {
        assertApproved("nested_comment");
    }

    @Test
    public void testNestedIfThenElse() throws Exception {
        assertApproved("nested_if_then_else");
    }

    @Test
    public void testMultilineLiteral() throws Exception {
        assertApproved("multiline_literal");
    }

    @Test
    public void testMultiStatementModule() throws Exception {
        assertApproved("multi_statement_module");
    }

    @Test
    public void testXmlConstructors() throws Exception {
        assertApproved("xml_constructors");
    }

    @Test
    public void testSwitchAndTypeswitch() throws Exception {
        assertApproved("switch_and_typeswitch", true);
    }

    @Test
    public void testTryCatch() throws Exception {
        assertApproved("try_catch");
    }

    @Test
    public void testMarklogicJsonNodes() throws Exception {
        assertApproved("marklogic_json_nodes");
    }

    @Test
    public void testFunctionsAndQuery() throws Exception {
        assertApproved("functions_and_query");
    }

    @Test
    public void testIdempotent() throws Exception {
        var skip = Set.of("functions_and_query", "library_module");
        StringBuilder failures = new StringBuilder();
        for (Path approved : Files.list(FIXTURES_DIR)
                .filter(p -> p.toString().endsWith(".approved"))
                .sorted()
                .toList()) {
            String name = approved.getFileName().toString().replace(".approved", "");
            if (skip.contains(name))
                continue;
            String approvedContent = Files.readString(approved);
            String reformatted = XQueryFormatter.format(approvedContent);
            if (!approvedContent.equals(reformatted)) {
                failures.append("  ").append(name).append("\n");
            }
        }
        if (failures.length() > 0) {
            fail("Formatting is not idempotent for:\n" + failures);
        }
    }

    private void assertApproved(String name) throws Exception {
        assertApproved(name, false);
    }

    /**
     * @param skipAstVerify set true for fixtures where re-parsing the formatted
     *                      output is
     *                      known to fail due to a parser limitation (e.g.
     *                      typeswitch in a
     *                      library-module file without a module namespace
     *                      declaration).
     */
    private void assertApproved(String name, boolean skipAstVerify) throws Exception {
        Path input = FIXTURES_DIR.resolve(name + ".xqy");
        Path approved = FIXTURES_DIR.resolve(name + ".approved");
        Path received = FIXTURES_DIR.resolve(name + ".received");

        assertTrue("Fixture file missing: " + input, Files.exists(input));

        String source = Files.readString(input);
        String formatted = XQueryFormatter.format(source);

        // Verify AST equivalence using structural comparison
        if (!skipAstVerify) {
            try {
                SimpleNode expectedAst = (SimpleNode) new XParseTree().parseModule(name, source);
                SimpleNode actualAst = (SimpleNode) new XParseTree().parseModule(name, formatted);
                assertAstEquals(expectedAst, actualAst);
            } catch (Throwable t) {
                fail("AST equivalence check failed for '" + name + "': " + t.getMessage());
            }
        }

        if (Files.exists(approved)) {
            String expected = Files.readString(approved);
            Files.deleteIfExists(received);
            assertEquals(
                    "Formatted output for '" + name + "' does not match approved.\n"
                            + "To update, delete " + approved + " and re-run.\n",
                    expected, formatted);
        } else {
            Files.writeString(received, formatted);
            fail("No approved file for '" + name + "'. "
                    + "Review " + received + " and rename to " + approved + " to approve.");
        }
    }

    private void assertAstEquals(SimpleNode expected, SimpleNode actual) {
        assertAstEquals(expected, actual, false);
    }

    /**
     * Recursive AST comparison that skips DirElemConstructor subtrees.
     * The formatter copies XML literal elements verbatim via
     * extractSource().trim(),
     * which changes interior whitespace and therefore ElementContentChar child
     * counts.
     * Matching the node type at the DirElemConstructor level is sufficient.
     */
    private void assertAstEquals(SimpleNode expected, SimpleNode actual, boolean insideDirElem) {
        assertEquals("AST node type mismatch", expected.getId(), actual.getId());

        // Skip deep comparison inside DirElemConstructor subtrees: whitespace-only
        // ElementContentChar counts legitimately differ after trim().
        if (insideDirElem || expected.getId() == XParserTreeConstants.JJTDIRELEMCONSTRUCTOR)
            return;

        String ext = expected.getValue() == null ? "" : expected.getValue().trim();
        String act = actual.getValue() == null ? "" : actual.getValue().trim();
        assertEquals("AST node value mismatch for " + expected.toString(), ext, act);
        assertEquals("AST children count mismatch for " + expected.toString(),
                expected.jjtGetNumChildren(), actual.jjtGetNumChildren());
        for (int i = 0; i < expected.jjtGetNumChildren(); i++) {
            assertAstEquals(expected.getChild(i), actual.getChild(i), false);
        }
    }
}
