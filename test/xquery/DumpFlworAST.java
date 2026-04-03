package xquery;
import org.junit.Test;
import org.w3c.xq30.XParseTree;
import org.w3c.xq30.SimpleNode;
import java.nio.file.Files;
import java.nio.file.Paths;
public class DumpFlworAST {
    @Test
    public void test() throws Exception {
        String input = Files.readString(Paths.get("test/xquery/fixtures/flwor_expression.xqy"));
        ((SimpleNode) new XParseTree().parseModule("test", input)).dump("");
    }
}
