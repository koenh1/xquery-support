package xquery;
import org.w3c.xq30.XParseTree;
import org.w3c.xq30.SimpleNode;
public class DumpElement {
    public static void main(String[] args) throws Exception {
        String input = "declare function f($x as element(foo, bar?)) {};";
        SimpleNode ast = (SimpleNode) new XParseTree().parseModule("test", input);
        ast.dump("");
    }
}
