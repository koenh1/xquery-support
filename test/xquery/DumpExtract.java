package xquery;
import org.w3c.xq30.XParseTree;
import org.w3c.xq30.SimpleNode;
import java.nio.file.Files;
import java.nio.file.Paths;
public class DumpExtract {
    public static void main(String[] args) throws Exception {
        String input = Files.readString(Paths.get("test/xquery/fixtures/library_module.xqy"));
        SimpleNode ast = (SimpleNode) new XParseTree().parseModule("test", input);
        printNodes(input.split("\n", -1), ast);
    }
    static void printNodes(String[] lines, SimpleNode node) {
        if (node.getId() == org.w3c.xq30.XParserTreeConstants.JJTELEMENTTEST) {
            String src = extractSource(lines, node);
            System.out.println("ElementTest extractSource: >>>>" + src + "<<<<");
        }
        for(int i=0; i<node.jjtGetNumChildren(); i++) printNodes(lines, (SimpleNode)node.getChild(i));
    }
    static String extractSource(String[] sourceLines, SimpleNode node) {
        try {
            if (node.beginLine == node.endLine) {
                return sourceLines[node.beginLine - 1].substring(node.beginColumn - 1, node.endColumn);
            }
            return "";
        } catch (Exception e) { return ""; }
    }
}
