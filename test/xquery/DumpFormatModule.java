package xquery;
import org.junit.Test;
import org.w3c.xq30.format.XQueryFormatter;
import java.nio.file.Files;
import java.nio.file.Paths;
public class DumpFormatModule {
    @Test
    public void test() throws Exception {
        String content = Files.readString(Paths.get("test/xquery/fixtures/module_with_functions.xqy"));
        System.out.println("Output:\n" + XQueryFormatter.format(content));
    }
}
