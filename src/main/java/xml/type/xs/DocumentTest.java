package xml.type.xs;

public class DocumentTest extends KindTest {
	private final KindTest child;

	public KindTest getChild() {
		return child;
	}

	public DocumentTest(KindTest child) {
		if (child != null
				&& !(child instanceof ElementTest || child instanceof SchemaElementTest))
			throw new IllegalArgumentException(child.toString());
		this.child = child;
	}

	public String toString() {
		return "document(" + child != null ? child.toString() : "" + ")";
	}

}
