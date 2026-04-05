package xml.type.xs;

import javax.xml.namespace.QName;

public class SchemaAttributeTest extends SchemaElementOrAttributeTest {

	public SchemaAttributeTest(QName name) {
		super(name);
	}
	
	public String toString() {
		return "schema-attribute("+getName()+")";
	}

}
