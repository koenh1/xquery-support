package xquery;
import org.w3c.xq30.XParseTree;
import org.w3c.xq30.SimpleNode;
import java.nio.file.Files;
import java.nio.file.Paths;
public class DumpOption {
    public static void main(String[] args) throws Exception {
        String input = Files.readString(Paths.get("test/xquery/fixtures/library_module.xqy"));
        SimpleNode ast = (SimpleNode) new XParseTree().parseModule("test", input);
        ast.dump("");
    }
}
