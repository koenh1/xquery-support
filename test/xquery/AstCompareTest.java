package xquery;
import org.junit.Test;
import org.w3c.xq30.XParseTree;
import org.w3c.xq30.SimpleNode;
import org.w3c.xq30.format.AstXQueryFormatter;
import java.nio.file.Files;
import java.nio.file.Paths;
import static org.junit.Assert.assertEquals;

public class AstCompareTest {

    @Test
    public void test() throws Exception {
        String input = Files.readString(Paths.get("test/xquery/fixtures/functions_and_query.xqy"));
        String formatted = AstXQueryFormatter.format(input);
        
        SimpleNode expected = (SimpleNode) new XParseTree().parseModule("test", input);
        SimpleNode actual = (SimpleNode) new XParseTree().parseModule("test", formatted);
        
        assertAstEquals(expected, actual);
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
}
