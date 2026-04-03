package xml.type.xs;

import javax.xml.namespace.QName;

public class PITest extends KindTest {
	private final QName name;
	private final String value;
	public PITest(QName name, String value) {
		this.name = name;
		this.value = value;
	}
	public QName getName() {
		return name;
	}
	public String getValue() {
		return value;
	}
	
	public String toString() {
		if (name != null&&value!=null)
			return "processing-instruction(" + getName() + " " + value+ ")";
		if (getName() != null)
			return "processing-instruction(" + getName() + ")";
		return "processing-instruction()";
		
	}
	
}
