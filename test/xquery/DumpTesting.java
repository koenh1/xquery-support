package xquery;
import org.w3c.xq30.format.XQueryFormatter;
import java.nio.file.Files;
import java.nio.file.Paths;
public class DumpTesting {
    public static void main(String[] args) throws Exception {
        String input = Files.readString(Paths.get("test/xquery/fixtures/library_module.xqy"));
        String first = XQueryFormatter.format(input);
        System.out.println("First:\n" + first + "---END---");
    }
}
