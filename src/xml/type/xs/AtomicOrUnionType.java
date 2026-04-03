package xml.type.xs;

import javax.xml.namespace.QName;

public class AtomicOrUnionType extends ItemType {
	private final QName name;

	public AtomicOrUnionType(QName name) {
		this.name = name;
	}

	public QName getName() {
		return name;
	}
	public String toString() {
		return name.toString();
	}
}
