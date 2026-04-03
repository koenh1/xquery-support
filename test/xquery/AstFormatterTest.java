package xquery;

import org.junit.Test;
import org.w3c.xq30.format.AstXQueryFormatter;

public class AstFormatterTest {
    @Test
    public void testFormatNestedIfThenElse() {
        String input = "if (1 = 1) then if (2 = 2) then 'yes' else 'no' else 'no'";
        System.out.println("Output:\n" + AstXQueryFormatter.format(input));
    }
}
