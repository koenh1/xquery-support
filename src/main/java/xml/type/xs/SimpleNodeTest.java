package xml.type.xs;

public abstract class SimpleNodeTest extends KindTest {

	private final String name;

	public String getName() {
		return name;
	}

	public SimpleNodeTest(String name) {
		this.name = name;
	}

	public String toString() {
		return name + "()";
	}

}