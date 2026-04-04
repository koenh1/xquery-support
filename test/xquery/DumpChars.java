import java.nio.file.Files;
import java.nio.file.Paths;
public class DumpChars {
    public static void main(String[] args) throws Exception {
        String input = Files.readString(Paths.get("test/xquery/fixtures/library_module.xqy"));
        String line10 = input.split("\n", -1)[9];
        System.out.println("Line: " + line10);
        for (int i=60; i<=70; i++) {
            System.out.println(i + ": '" + line10.charAt(i-1) + "'");
        }
    }
}
