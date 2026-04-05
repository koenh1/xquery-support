package xml.type.xs;

public enum OccurrenceIndicator {
	ZeroOrMore("*"), OneOrMore("+"), ZeroOrOne("?"), One("");
	private final java.lang.String character;

	OccurrenceIndicator(java.lang.String s) {
		this.character = s;
	}

	public java.lang.String getCharacter() {
		return character;
	}

	public static OccurrenceIndicator parse(String value) {
		if (value == null || value.equals(""))
			return One;
		if (value.equals("*"))
			return ZeroOrMore;
		if (value.equals("+"))
			return OneOrMore;
		if (value.equals("?"))
			return ZeroOrOne;
		throw new IllegalArgumentException(value);
	}

}
