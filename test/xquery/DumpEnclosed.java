package xquery;
import org.junit.Test;
import org.w3c.xq30.format.XQueryFormatter;
public class DumpEnclosed {
    @Test
    public void test() {
        System.out.println("Output:\n" + XQueryFormatter.format("declare function ns:add($a, $b) { $a + $b }; 1"));
    }
}
