package xml.type.xs;

import org.w3c.xq30.*;

import static org.w3c.xq30.XParserTreeConstants.*;

public class TypeParser {
	// private AbstractType type;

	public TypeParser(SimpleNode node) {
		node.jjtAccept(new XParserVisitor() {

			@Override
			public Object visit(SimpleNode node, Object data) {
				switch (node.getId()) {
					case JJTTYPEDECLARATION:
						break;
					case JJTSEQUENCETYPE:
						break;
					case JJTITEMTYPE:
						break;
					case JJTATOMICORUNIONTYPE:
						break;
				}
				return data;
			}
		}, null);
	}
}
