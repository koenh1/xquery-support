package xml.type.xs;

import javax.xml.namespace.QName;

public class ElementTest extends ElementOrAttributeTest {
	public boolean isOptional() {
		return optional;
	}

	private final boolean optional;

	public ElementTest(boolean isWildcard, QName name, QName type,
			boolean optional) {
		super(isWildcard, name, type);
		this.optional = optional;
	}

	public String toString() {
		if (getType() != null)
			return "element(" + getName() + "," + getType() + ")";
		if (getName() != null)
			return "element(" + getName() + (isOptional() ? "?" : "") + ")";
		return "element()";
	}

}
