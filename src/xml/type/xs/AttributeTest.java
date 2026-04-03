package xml.type.xs;

import javax.xml.namespace.QName;

public class AttributeTest extends ElementOrAttributeTest {

	public AttributeTest(boolean isWildcard, QName name, QName type) {
		super(isWildcard, name, type);
	}

	public String toString() {
		if (getType() != null)
			return "attribute(" + getName() + "," + getType() + ")";
		if (getName() != null)
			return "attribute(" + getName() + ")";
		return "attribute()";
	}

}
