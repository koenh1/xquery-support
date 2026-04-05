package xml.type.xs;

public class SequenceType extends AbstractType {
	private final ItemType itemType;
	private final OccurrenceIndicator occurs;

	public SequenceType(ItemType itemType, OccurrenceIndicator occurs) {
		this.itemType = itemType;
		this.occurs = occurs;
	}

	public ItemType getItemType() {
		return itemType;
	}

	public OccurrenceIndicator getOccurs() {
		return occurs;
	}

	public String toString() {
		return itemType.toString() + occurs.getCharacter();
	}
}
