package xquery;
import org.w3c.xq30.format.AstXQueryFormatter;
public class DumpTry {
    public static void main(String[] args) throws Exception {
        System.out.println(AstXQueryFormatter.format("try { 1 } catch ($e) { 2 }", 2, true));
    }
}
