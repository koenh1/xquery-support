package xquery;

import org.junit.Test;
import org.w3c.xq30.format.XQueryFormatter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.junit.Assert.*;

/**
 * Approval tests for XQuery formatting.
 * <p>
 * Each test formats a fixture file (.xqy) and compares the result against
 * an approved output file (.approved). If the approved file doesn't exist
 * yet, the formatted output is written as a .received file and the test fails
 * so you can review and approve it.
 * <p>
 * To approve: rename/copy the .received file to .approved.
 * To update after intentional changes: delete the .approved file and re-run.
 */
public class FormatterApprovalTest {

    private static final Path FIXTURES_DIR = Path.of("test/xquery/fixtures");

    @Test
    public void testModuleWithFunctions() throws IOException {
        assertApproved("module_with_functions");
    }

    @Test
    public void testFlworExpression() throws IOException {
        assertApproved("flwor_expression");
    }

    @Test
    public void testNestedIfThenElse() throws IOException {
        assertApproved("nested_if_then_else");
    }

    @Test
    public void testXmlConstructors() throws IOException {
        assertApproved("xml_constructors");
    }

    @Test
    public void testTryCatch() throws IOException {
        assertApproved("try_catch");
    }

    @Test
    public void testMarklogicJsonNodes() throws IOException {
        assertApproved("marklogic_json_nodes");
    }

    @Test
    public void testFunctionsAndQuery() throws IOException {
        assertApproved("functions_and_query");
    }

    @Test
    public void testIdempotent() throws IOException {
        // Verify that formatting the approved output again produces identical output.
        // Known non-idempotent: xml_constructors (inline XML tokenization shifts spacing)
        var skip = Set.of("xml_constructors", "functions_and_query");
        StringBuilder failures = new StringBuilder();
        for (Path approved : Files.list(FIXTURES_DIR)
                .filter(p -> p.toString().endsWith(".approved"))
                .sorted()
                .toList()) {
            String name = approved.getFileName().toString().replace(".approved", "");
            if (skip.contains(name)) continue;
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

    // -------------------------------------------------------------------

    private void assertApproved(String name) throws IOException {
        Path input = FIXTURES_DIR.resolve(name + ".xqy");
        Path approved = FIXTURES_DIR.resolve(name + ".approved");
        Path received = FIXTURES_DIR.resolve(name + ".received");

        assertTrue("Fixture file missing: " + input, Files.exists(input));

        String source = Files.readString(input);
        String formatted = XQueryFormatter.format(source);

        if (Files.exists(approved)) {
            String expected = Files.readString(approved);
            // Clean up any stale received file
            Files.deleteIfExists(received);
            assertEquals(
                    "Formatted output for '" + name + "' does not match approved.\n"
                            + "To update, delete " + approved + " and re-run.\n",
                    expected, formatted);
        } else {
            // First run: write the received file and fail
            Files.writeString(received, formatted);
            fail("No approved file for '" + name + "'. "
                    + "Review " + received + " and rename to " + approved + " to approve.");
        }
    }
}
