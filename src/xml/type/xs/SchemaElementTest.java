package xml.type.xs;


public class SchemaElementTest extends SchemaElementOrAttributeTest {

	public SchemaElementTest(javax.xml.namespace.QName name) {
		super(name);
	}
	public String toString() {
		return "schema-element("+getName()+")";
	}

}
