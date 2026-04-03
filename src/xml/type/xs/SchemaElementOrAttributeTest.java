package xml.type.xs;

import javax.xml.namespace.QName;


public abstract class SchemaElementOrAttributeTest extends KindTest {
	private final QName name;

	public SchemaElementOrAttributeTest(QName name) {
		this.name = name;
	}

	public QName getName() {
		return name;
	}

}