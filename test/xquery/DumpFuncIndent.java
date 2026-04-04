package xquery;
import org.junit.Test;
import org.w3c.xq30.format.XQueryFormatter;
public class DumpFuncIndent {
    @Test
    public void test() {
        System.out.println("Output:\n" + XQueryFormatter.format("declare function ns:add($a, $b) { $a + $b };"));
        System.out.println("FLWOR:\n" + XQueryFormatter.format("for $x in (1,2) let $y := 1 return $y"));
    }
}
