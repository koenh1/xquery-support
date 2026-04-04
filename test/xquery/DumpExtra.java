package xquery;
import org.w3c.xq30.format.XQueryFormatter;
public class DumpExtra {
    public static void main(String[] args) throws Exception {
        System.out.println(XQueryFormatter.format("declare function f($c as element(foo)*) {};"));
    }
}
