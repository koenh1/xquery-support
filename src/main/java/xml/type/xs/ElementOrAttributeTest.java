package xml.type.xs;

import javax.xml.namespace.QName;

public class ElementOrAttributeTest extends KindTest {
	private final boolean isWildcard;
	private final QName name;
	public boolean isWildcard() {
		return isWildcard;
	}
	public QName getName() {
		return name;
	}
	public QName getType() {
		return type;
	}
	private final QName type;
	public ElementOrAttributeTest(boolean isWildcard, QName name, QName type) {
		this.isWildcard = isWildcard;
		this.name = name;
		this.type = type;
	}

}
