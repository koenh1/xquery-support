package xquery;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;

import org.w3c.xq30.Node;
import org.w3c.xq30.ParseException;
import org.w3c.xq30.SimpleNode;
import org.w3c.xq30.XParseTree;
import org.w3c.xq30.Xq2xml;

public class Test {

	@org.junit.Test
	public void testParseSimpleXQuery() throws ParseException, IOException {
		XParseTree p = new XParseTree();
		Node n = p.parseModule("test", "1 + 2");
		StringWriter s = new StringWriter();
		Xq2xml.convert("", new PrintWriter(s), (SimpleNode) n);
		System.out.println(s);
		org.junit.Assert.assertNotNull(n);
	}

	@org.junit.Test
	public void testParseFlwor() throws ParseException, IOException {
		XParseTree p = new XParseTree();
		Node n = p.parseModule("test", "for $x in (1,2,3) return $x * 2");
		StringWriter s = new StringWriter();
		Xq2xml.convert("", new PrintWriter(s), (SimpleNode) n);
		System.out.println(s);
		org.junit.Assert.assertNotNull(n);
	}
}
