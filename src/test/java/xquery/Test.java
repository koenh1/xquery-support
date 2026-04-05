package xquery;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;

import org.w3c.xq30.Node;
import org.w3c.xq30.ParseException;
import org.w3c.xq30.SimpleNode;
import org.w3c.xq30.XParseTree;
import org.w3c.xq30.XParser;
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

	@org.junit.Test
	public void testParseCatalog() throws ParseException, IOException {
		String code = """
				module namespace fn = "http://www.w3.org/2005/xpath-functions";

				declare namespace xs="http://www.w3.org/2001/XMLSchema";

				declare function fn:concat($arg1 as xs:anyAtomicType?) as xs:string external;
				declare function fn:ceiling($arg1 as xs:numeric?) as xs:numeric? external;
				declare function fn:exactly-one($arg1 as item()*) as item() external;
				declare function fn:error([$arg1 as xs:QName?],[$arg2 as xs:string],[$arg3 as item()*]) as empty-sequence() external;
				""";
		XParser parser = new XParser(new java.io.StringReader(code));
		Node n = parser.START();
		StringWriter s = new StringWriter();
		Xq2xml.convert("", new PrintWriter(s), (SimpleNode) n);
		System.out.println(s);
		org.junit.Assert.assertNotNull(n);
	}

}
