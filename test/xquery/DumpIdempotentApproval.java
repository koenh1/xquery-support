package xquery;
import org.junit.Test;
import org.w3c.xq30.format.XQueryFormatter;
import java.nio.file.Files;
import java.nio.file.Paths;
public class DumpIdempotentApproval {
    @Test
    public void test() throws Exception {
        String input = Files.readString(Paths.get("test/xquery/fixtures/flwor_expression.xqy"));
        String first = XQueryFormatter.format(input);
        String second = XQueryFormatter.format(first);
        System.out.println("First equals Second: " + first.equals(second));
        System.out.println("First length: " + first.length() + ", Second length: " + second.length());
        for(int i=0; i<Math.min(first.length(), second.length()); i++) {
            if(first.charAt(i) != second.charAt(i)) {
                System.out.println("Diff at " + i + ": " + (int)first.charAt(i) + " vs " + (int)second.charAt(i));
                break;
            }
        }
    }
}
