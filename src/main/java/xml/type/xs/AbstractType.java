package xml.type.xs;

import java.util.ArrayList;
import java.util.List;

import javax.xml.namespace.NamespaceContext;
import javax.xml.namespace.QName;

import org.w3c.xq30.SimpleNode;

import static org.w3c.xq30.XParserTreeConstants.*;

public abstract class AbstractType {
	static SimpleNode select(SimpleNode node, int... type) {
		for (int i = 0; i < type.length && node != null; i++)
			node = select(node, type[i]);
		return node;
	}

	static SimpleNode select(SimpleNode node, int type) {
		if (node != null)
			for (int i = 0; i < node.jjtGetNumChildren(); i++)
				if (node.getChild(i).getId() == type)
					return node.getChild(i);
		return null;
	}

	public static AbstractType getSequenceType(NamespaceContext context, SimpleNode node) {
		assert node.getId() == JJTTYPEDECLARATION || node.getId() == JJTSEQUENCETYPE;
		if (node.getId() == JJTTYPEDECLARATION)
			node = select(node, JJTSEQUENCETYPE);
		// EmptySequence is not a production in the xquery30 grammar
		// SimpleNode empty = select(node, JJTEMPTYSEQUENCE);
		// if (empty != null)
		//	return new EmptySequence();
		SimpleNode type = select(node, JJTITEMTYPE);
		SimpleNode occurs = select(node, JJTOCCURRENCEINDICATOR);
		OccurrenceIndicator occurrence = OccurrenceIndicator.One;
		if (occurs != null)
			occurrence = OccurrenceIndicator.parse(occurs.getValue());
		return new SequenceType(getItemType(context, type), occurrence);
	}

	private static ItemType getItemType(NamespaceContext context, SimpleNode node) {
		assert node.getId() == JJTITEMTYPE;
		if (node.jjtGetNumChildren() == 0)
			return new AnyItem();
		SimpleNode paren = select(node, JJTPARENTHESIZEDITEMTYPE, JJTITEMTYPE);
		if (paren != null)
			return getItemType(context, paren);
		SimpleNode atom = select(node, JJTATOMICORUNIONTYPE);
		if (atom != null)
			return getAtomicType(context, atom);
		SimpleNode func = select(node, JJTFUNCTIONTEST);
		if (func != null)
			return getFunctionTest(context, func.getChild(0));
		return getKindTest(context, node.getChild(0));
	}

	private static ItemType getKindTest(NamespaceContext context, SimpleNode node) {
		switch (node.getId()) {
		case JJTANYKINDTEST:
			return new AnyKindTest();
		// BinaryTest, ObjectNodeTest, ArrayNodeTest are vendor extensions
		// not present in the standard xquery30 grammar
		// case JJTBINARYTEST:
		//	return new BinaryTest();
		case JJTTEXTTEST:
			return new TextTest();
		// case JJTOBJECTNODETEST:
		//	return new ObjectNodeTest();
		// case JJTARRAYNODETEST:
		//	return new ArrayNodeTest();
		case JJTCOMMENTTEST:
			return new CommentTest();
		case JJTNAMESPACENODETEST:
			return new NamespaceNodeTest();
		case JJTPITEST:
			SimpleNode n = select(node, JJTQNAME);
			SimpleNode s = select(node, JJTSTRINGLITERAL);
			return new PITest(n != null ? getQName(context, n) : null, s != null ? s.getValue() : null);
		case JJTDOCUMENTTEST:
			ItemType ch = node.jjtGetNumChildren() == 1 ? getKindTest(context, node.getChild(0)) : null;
			return new DocumentTest((KindTest) ch);
		case JJTELEMENTTEST:
			n = select(node, JJTELEMENTNAMEORWILDCARD, JJTELEMENTNAME, JJTQNAME);
			s = select(node, JJTTYPENAME, JJTQNAME);
			return new ElementTest(n == null, getQName(context, n), getQName(context, s), "?".equals(node.getValue()));
		case JJTATTRIBUTETEST:
			n = select(node, JJTELEMENTNAMEORWILDCARD, JJTELEMENTNAME, JJTQNAME);
			s = select(node, JJTTYPENAME, JJTQNAME);
			return new AttributeTest(n == null, getQName(context, n), getQName(context, s));
		case JJTSCHEMAELEMENTTEST:
			n = select(node, JJTELEMENTDECLARATION, JJTELEMENTNAME);
			QName name = getQName(context, n.getChild(0));
			return new SchemaElementTest(name);
		case JJTSCHEMAATTRIBUTETEST:
			n = select(node, JJTATTRIBUTEDECLARATION, JJTATTRIBUTENAME);
			name = getQName(context, n.getChild(0));
			return new SchemaAttributeTest(name);
		}
		throw new RuntimeException();
	}

	private static FunctionTest getFunctionTest(NamespaceContext context, SimpleNode func) {
		switch (func.getId()) {
		case JJTANYFUNCTIONTEST:
			return new AnyFunctionTest();
		case JJTTYPEDFUNCTIONTEST:
			List<AbstractType> argumentTypes = new ArrayList<>();
			for (int i = 0; i < func.jjtGetNumChildren() - 1; i++)
				argumentTypes.add(getSequenceType(context, func.getChild(i)));
			AbstractType resultType = getSequenceType(context, func.getChild(func.jjtGetNumChildren() - 1));
			return new TypedFunctionTest(argumentTypes, resultType);
		}
		throw new RuntimeException();
	}

	private static QName getQName(NamespaceContext context, SimpleNode name) {
		if (name == null)
			return null;
		String s = name.getValue();
		switch (name.getId()) {
		case JJTQNAME:
			int ix = s.indexOf(':');
			return ix > 0
					? new QName(context.getNamespaceURI(s.substring(0, ix)), s.substring(ix + 1), s.substring(0, ix))
					: new QName(s);
		case JJTURIQUALIFIEDNAME:
			return new QName(s.substring(2, s.indexOf("}")), s.substring(s.indexOf("}") + 1));
		}
		throw new RuntimeException();
	}

	private static ItemType getAtomicType(NamespaceContext context, SimpleNode atom) {
		SimpleNode node = select(atom, JJTQNAME);
		if (node == null)
			node = select(atom, JJTURIQUALIFIEDNAME);
		return new AtomicOrUnionType(getQName(context, node));
	}

}
