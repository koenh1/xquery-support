package xquery;
import org.w3c.xq30.format.XQueryFormatter;
import org.w3c.xq30.XParseTree;
import org.w3c.xq30.SimpleNode;
import org.w3c.xq30.XParserTreeConstants;
import java.nio.file.Files;
import java.nio.file.Paths;
public class DumpSource {
    public static void main(String[] args) throws Exception {
        String input = Files.readString(Paths.get("test/xquery/fixtures/library_module.xqy"));
        SimpleNode ast = (SimpleNode) new XParseTree().parseModule("test", input);
        printFunctions(input.split("\n", -1), ast);
    }
    static void printFunctions(String[] lines, SimpleNode node) {
        if (node.getId() == XParserTreeConstants.JJTFUNCTIONDECL) {
            System.out.println("FunctionDecl Source: " + extractSource(lines, node));
        }
        for(int i=0; i<node.jjtGetNumChildren(); i++) printFunctions(lines, node.getChild(i));
    }
    static String extractSource(String[] sourceLines, SimpleNode node) {
        if (node.beginLine == 0 || node.endLine == 0 || sourceLines == null) return "";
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
            return "";
        }
    }
}
