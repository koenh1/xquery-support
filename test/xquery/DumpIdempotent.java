package xquery;
import org.junit.Test;
import org.w3c.xq30.format.XQueryFormatter;
public class DumpIdempotent {
    @Test
    public void test() {
        String input = "for $x in (1, 2, 3)\n  let $y := $x * 2\n  where $y > 2\n  order by $y descending\n  return\n    $y\n";
        String first = XQueryFormatter.format(input);
        String second = XQueryFormatter.format(first);
        System.out.println("First:\n>>>" + first + "<<<");
        System.out.println("Second:\n>>>" + second + "<<<");
    }
}
