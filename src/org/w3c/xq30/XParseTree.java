package org.w3c.xq30;

import static org.w3c.xq30.XParserTreeConstants.*;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileReader;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Properties;
import java.util.Set;

import javax.xml.namespace.NamespaceContext;

public class XParseTree {

	public static void main(String[] args) throws Exception {
		XParseTree p = new XParseTree();
		for (String arg : args) {
			p.parseDirectory(new File(arg));
		}
	}

	public void parseDirectory(File dir) throws FileNotFoundException,
			ParseException {
		parse(dir, dir);
		reorderDependencies(rootNode);
		resolve(rootNode);
	}

	public Node parseFunction(String path, String s) throws ParseException {
		XParser parser = new XParser(path, new StringReader(s));
		parser.AnnotatedDecl();
		return parser.jjtree.popNode();
	}

	public Node parseModule(String path, String s) throws ParseException {
		XParser parser = new XParser(path, new StringReader(s));
		SimpleNode module = parser.START();
		return module;
	}

	private void parse(File f, File base) throws FileNotFoundException,
			ParseException {
		if (f.isDirectory()) {
			for (File ff : f.listFiles())
				parse(ff, base);
		} else if (f.getName().indexOf(".xq") > 0) {
			String path = base.toURI().relativize(f.toURI()).getPath();
			Reader stream = new FileReader(f);
			try {
				XParser parser = new XParser(path, stream);
				SimpleNode module = parser.START();
				rootNode.jjtAddChild(module, rootNode.jjtGetNumChildren());
				module.dump("");
			} catch (ParseException ex) {
				if (ex.currentToken != null)
					System.out.println(ex.getMessage() + " in " + f + " at ("
							+ ex.currentToken.beginLine + ","
							+ ex.currentToken.beginColumn + ")-("
							+ ex.currentToken.endLine + ","
							+ ex.currentToken.endColumn + ")");
				else {
					System.out.println(ex.getMessage() + " in " + f);
					ex.printStackTrace(System.out);
				}
			}
		}
	}

	private static Set<String> defaultFunctions = Set.of("doc", "document", "last", "concat", "exists", "count",
			"fn:count", "fn:doc", "fn:document", "fn:last", "fn:concat", "fn:exists");

	private SimpleNode rootNode = new SimpleNode(-1);

	private static class Scoped {
		private final SimpleNode node;

		public SimpleNode getNode() {
			return node;
		}

		public Scoped(SimpleNode node) {
			this.node = node;
		}

		public String toString() {
			StringBuilder b = new StringBuilder();
			if (node.m_value != null)
				b.append(node.m_value);
			// if (node.parser != null && node.parser.getModuleName() != null)
			// b.append(" at " + node.parser.getModuleName());
			b.append(" at line " + node.beginLine + ", column "
					+ node.beginColumn);
			return b.toString();
		}

	}

	private static class Namespace {
		public static Namespace NULL = new Namespace("", "") {

			@Override
			public String toString() {
				return "";
			}

		};
		private final String uri;
		private final String prefix;

		public Namespace(String uri, String prefix) {
			this.uri = uri;
			this.prefix = prefix;
		}

		public String getUri() {
			return uri;
		}

		public String getPrefix() {
			return prefix;
		}

		@Override
		public String toString() {
			return "Namespace [uri=" + uri + ", prefix=" + prefix + "]";
		}

		@Override
		public int hashCode() {
			return uri.hashCode() * 31 + prefix.hashCode();
		}

		@Override
		public boolean equals(Object obj) {
			return obj.getClass() == getClass()
					&& ((Namespace) obj).prefix.equals(prefix)
					&& ((Namespace) obj).uri.equals(uri);
		}

		public String toString(String localName) {
			if (prefix == null || prefix.length() == 0)
				return localName;
			return prefix + ":" + localName;
		}
	}

	private static class QName {
		private final Namespace namespace;
		private final String localName;

		public QName(Namespace namespace, String localName) {
			this.namespace = namespace;
			this.localName = localName;
		}

		public QName(String localName) {
			this.namespace = Namespace.NULL;
			this.localName = localName;
		}

		public Namespace getNamespace() {
			return namespace;
		}

		public String getLocalName() {
			return localName;
		}

		@Override
		public String toString() {
			return namespace.toString(localName);
		}

		@Override
		public int hashCode() {
			return namespace.hashCode() * 31 + localName.hashCode();
		}

		@Override
		public boolean equals(Object obj) {
			if (this == obj)
				return true;
			if (obj == null)
				return false;
			if (getClass() != obj.getClass())
				return false;
			QName other = (QName) obj;
			return localName.equals(other.localName)
					&& namespace.equals(other.namespace);
		}

	}

	private static class Variable extends Scoped {
		private final QName name;

		public Variable(SimpleNode node, QName name) {
			super(node);
			this.name = name;
		}

		public QName getName() {
			return name;
		}

		@Override
		public String toString() {
			return "Variable " + name + " " + super.toString();
		}
	}

	private static class AnonymousFunction extends Scoped {
		protected final List<Variable> arguments = new LinkedList<Variable>();

		public AnonymousFunction(SimpleNode node) {
			super(node);
		}

		@Override
		public String toString() {
			return "Function(" + arguments + ")";
		}

		public void addArgument(Variable v) {
			for (Variable vv : arguments)
				if (vv.getName().equals(v.getName()))
					throw new IllegalArgumentException("duplicate argument "
							+ v.getName());
			arguments.add(v);
		}
	}

	private static class Function extends AnonymousFunction {
		private final QName name;

		public Function(SimpleNode node, QName name) {
			super(node);
			this.name = name;
		}

		public QName getName() {
			return name;
		}

		@Override
		public String toString() {
			return "Function " + name + "(" + arguments + ")";
		}

	}

	private static class VarRef extends Scoped {
		private final QName name;
		private Variable variable;

		public VarRef(SimpleNode node, QName name) {
			super(node);
			this.name = name;
		}

		public QName getName() {
			return name;
		}

		public Variable getVariable() {
			return variable;
		}

		public void setVariable(Variable variable) {
			this.variable = variable;
		}

		@Override
		public String toString() {
			if (variable == null)
				return "VarRef [name=" + name + ", unresolved]";
			return "VarRef [" + variable + "]";
		}
	}

	private static class FunctionCall extends Scoped {
		private final QName name;
		private Function function;
		private List<SimpleNode> arguments = new LinkedList<>();

		public FunctionCall(SimpleNode node, QName name) {
			super(node);
			this.name = name;
		}

		public QName getName() {
			return name;
		}

		public Function getFunction() {
			return function;
		}

		public void setFunction(Function function) {
			this.function = function;
		}

		@Override
		public String toString() {
			return "FunctionCall [name=" + name + ", function=" + function
					+ ", arguments=" + arguments + "]";
		}

		public void addArgument(SimpleNode node) {
			arguments.add(node);
		}
	}

	private static SimpleNode select(SimpleNode node, int... type) {
		for (int i = 0; i < type.length && node != null; i++)
			node = select(node, type[i]);
		return node;
	}

	private static SimpleNode select(SimpleNode node, int type) {
		if (node != null)
			for (int i = 0; i < node.jjtGetNumChildren(); i++)
				if (node.getChild(i).id == type)
					return node.getChild(i);
		return null;
	}

	private static SimpleNode selectAt(SimpleNode node, int type, int off) {
		for (int i = 0; i < node.jjtGetNumChildren(); i++)
			if (node.getChild(i).id == type && off-- == 0)
				return node.getChild(i);
		return null;
	}

	private static boolean in(SimpleNode node, int type, int pos) {
		if (node.id == type)
			return true;
		if (node.getParent() != null && node.getParent().children[pos] == node)
			return in(node.getParent(), type, pos);
		return false;
	}

	private class Scope {
		private final SimpleNode node;
		private final Map<QName, Variable> vars;
		private final Map<QName, Function> func;
		private final Scope parent;

		public SimpleNode getNode() {
			return node;
		}

		public Scope getParent() {
			return parent;
		}

		public Scope(Scope parent, SimpleNode node) {
			this.parent = parent;
			this.node = node;
			this.vars = new HashMap<>();
			this.func = new HashMap<>();
		}

		private Variable lookupVariable(QName name) {
			Variable v = vars.get(name);
			if (v == null && parent != null)
				v = parent.lookupVariable(name);
			return v;
		}

		private Function lookupFunction(QName name) {
			Function v = func.get(name);
			if (v == null && parent != null)
				v = parent.lookupFunction(name);
			return v;
		}

		public void add(Variable v) {
			vars.put(v.getName(), v);
		}

		public void add(Function v) {
			func.put(v.getName(), v);
		}
	}

	private Scope scope = new Scope(null, null);
	private Namespace currentNamespace;
	private AnonymousFunction currentFunction;
	private FunctionCall currentFunctionCall;

	public void reorderDependencies(SimpleNode root) {
		final Map<String, List<Namespace>> depends = new HashMap<>();
		final Map<SimpleNode, Namespace> modules = new HashMap<>();
		final Map<Namespace, String> importLocations = new HashMap<>();
		final Map<SimpleNode, String> names = new HashMap<>();
		root.jjtAccept(new XParserVisitor() {

			@Override
			public Object visit(SimpleNode node, Object data) {
				try {
					switch (node.id) {
						case JJTMODULEDECL:
							SimpleNode name = select(node, JJTNCNAME);
							SimpleNode uri = select(node, JJTURILITERAL,
									JJTSTRINGLITERAL);
							currentNamespace = new Namespace(uri.m_value,
									name.m_value);
						case JJTMAINMODULE:
							node.childrenAccept(this, data);
							break;
						case JJTMODULEIMPORT:
							name = select(node, JJTNCNAME);
							uri = select(node, JJTURILITERAL, JJTSTRINGLITERAL);
							Namespace ns = new Namespace(uri.m_value, name.m_value);
							SimpleNode uri2 = select(
									selectAt(node, JJTURILITERAL, 1),
									JJTSTRINGLITERAL);
							List<Namespace> p = depends.get(node.parser
									.getModuleName());
							if (p == null)
								depends.put(node.parser.getModuleName(),
										p = new LinkedList<>());
							if (uri2 != null) {
								String u = uri2.m_value.substring(1,
										uri2.m_value.length() - 1);
								u = new URI(node.parser.getModuleName()).resolve(u)
										.getPath();
								String g = importLocations.get(ns);
								if (g != null && !g.equals(u)) {
									throw new ParseException("uri " + u
											+ " for namespace " + ns
											+ " does not match with " + g + " at "
											+ print(node));
								}
								importLocations.put(ns, u);
							}
							p.add(ns);
							break;
						case JJTMODULE:
							currentNamespace = null;
							node.childrenAccept(this, data);
							names.put(node, node.parser.getModuleName());
							modules.put(node, currentNamespace);
							break;
						default:
							node.childrenAccept(this, data);

					}
				} catch (ParseException e) {
					throw new RuntimeException(e);
				} catch (URISyntaxException e) {
					throw new RuntimeException(e);
				}
				return data;
			}

		}, null);
		SimpleNode[] nodes = new SimpleNode[root.jjtGetNumChildren()];
		if (root.children == null)
			return;
		System.arraycopy(root.children, 0, nodes, 0, nodes.length);
		for (int i = 0; i < nodes.length; i++) {
			String loc = names.get(nodes[i]);
			for (int j = i + 1; j < nodes.length; j++) {
				String loc2 = names.get(nodes[j]);
				if (depends.get(loc) != null)
					for (Namespace ns : depends.get(loc)) {
						String r = importLocations.get(ns);
						if (r.equals(loc2) || r.endsWith(loc2)) {
							SimpleNode t = nodes[i];
							nodes[i] = nodes[j];
							nodes[j] = t;
						}
					}
			}
		}
		System.out.println("order");
		for (SimpleNode n : nodes)
			System.out.println(n.parser.getModuleName());
		System.arraycopy(nodes, 0, root.children, 0, nodes.length);
	}

	private static String print(SimpleNode node) {
		StringBuilder b = new StringBuilder();
		if (node.m_value != null)
			b.append(node.m_value);
		if (node.parser != null && node.parser.getModuleName() != null)
			b.append(" at " + node.parser.getModuleName());
		b.append(" at line " + node.beginLine + ", column " + node.beginColumn);
		return b.toString();
	}

	private Map<String, Namespace> defaultNamespaces = new HashMap<>();

	public XParseTree() {
		Properties p = new Properties();
		try {
			String path = getClass().getPackage().getName().replace('.', '/')
					+ "/default-namespaces.properties";
			p.load(getClass().getClassLoader().getResourceAsStream(path));
		} catch (IOException e) {
			e.printStackTrace();
		}
		for (Entry<Object, Object> e : p.entrySet())
			defaultNamespaces.put(e.getKey().toString(), new Namespace(e
					.getValue().toString(), e.getKey().toString()));
	}

	public void resolve(SimpleNode module) {
		final Map<String, Namespace> namespaces = new HashMap<>();
		namespaces.put("", Namespace.NULL);
		namespaces.putAll(defaultNamespaces);
		final NamespaceContext context = new NamespaceContext() {

			@Override
			public String getNamespaceURI(String prefix) {
				if (!namespaces.containsKey(prefix))
					throw new IllegalArgumentException("undeclared namespace "
							+ prefix);
				return namespaces.get(prefix).getUri();
			}

			@Override
			public String getPrefix(String namespaceURI) {
				for (Map.Entry<String, Namespace> e : namespaces.entrySet())
					if (e.getValue().getUri().equals(namespaceURI))
						return e.getKey();
				return null;
			}

			@Override
			public Iterator getPrefixes(String namespaceURI) {
				List<String> r = new ArrayList<>();
				for (Namespace ns : namespaces.values())
					if (ns.getUri().equals(namespaceURI))
						r.add(ns.getPrefix());
				return r.iterator();
			}
		};
		final Map<QName, List<Function>> functions = new HashMap<>();
		module.jjtAccept(new XParserVisitor() {

			private void declare(SimpleNode node, Variable v, int root)
					throws ParseException {
				Variable vv = scope.lookupVariable(v.getName());
				if (vv != null && !vv.getName().localName.equals("_")) {
					System.err.println("warning, redeclaration of "
							+ v.getName() + " at " + print(node)
							+ "\nwas declared at " + print(vv.getNode()));
					if (root == JJTMODULE)
						throw new ParseException("warning, redeclaration of "
								+ v.getName() + " at " + print(node));
				}
				Scope s = scope;
				while (s.getNode().id != root && s != null)
					s = s.getParent();
				s.add(v);
			}

			private void declare(SimpleNode node, Function f, int root)
					throws ParseException {
				Function vv = scope.lookupFunction(f.getName());
				if (vv != null) {
					System.err.println("warning, redeclaration of "
							+ f.getName() + " at " + print(node));
					if (root == JJTMODULE)
						throw new ParseException("warning, redeclaration of "
								+ f.getName() + " at " + print(node));
				}
				Scope s = scope;
				while (s.getNode().id != root && s != null)
					s = s.getParent();
				s.add(f);
			}

			@Override
			public Object visit(SimpleNode node, Object data) {
				scope = new Scope(scope, node);
				try {
					switch (node.id) {
						case JJTMODULEDECL:
							SimpleNode name = select(node, JJTNCNAME);
							SimpleNode uri = select(node, JJTURILITERAL,
									JJTSTRINGLITERAL);
							currentNamespace = new Namespace(uri.m_value,
									name.m_value);
							break;
						case JJTMODULEIMPORT:
							name = select(node, JJTNCNAME);
							uri = select(node, JJTURILITERAL, JJTSTRINGLITERAL);
							Namespace ns = new Namespace(uri.m_value, name.m_value);
							namespaces.put(name.m_value, ns);
							break;
						case JJTNAMESPACEDECL:
							name = select(node, JJTNCNAME);
							uri = select(node, JJTURILITERAL, JJTSTRINGLITERAL);
							ns = new Namespace(uri.m_value, name.m_value);
							namespaces.put(name.m_value, ns);
							break;
						case JJTLETBINDING:
						case JJTFORBINDING:
						case JJTVARDECL:
							name = select(node, JJTVARNAME, JJTQNAME);
							String qname = name.m_value;
							int ix = qname.indexOf(':');
							Variable v = new Variable(node, new QName(namespaces
									.get(qname.substring(0, ix < 0 ? 0 : ix)),
									qname.substring(ix + 1)));
							int scopeid = JJTMODULE;
							if (node.id == JJTLETBINDING
									|| node.id == JJTFORBINDING)
								scopeid = JJTFLWOREXPR11;
							declare(node, v, scopeid);
							SimpleNode type = select(node, JJTTYPEDECLARATION);
							node.childrenAccept(this, data);
							break;
						case JJTINLINEFUNCTIONEXPR:
							currentFunction = new AnonymousFunction(node);
							break;
						case JJTFUNCTIONDECL:
							name = select(node, JJTFUNCTIONQNAME);
							qname = name.m_value;
							ix = qname.indexOf(':');
							if (ix < 0)
								throw new ParseException(
										"no namespace prefix for function " + qname
												+ " at " + print(node));
							ns = namespaces
									.get(qname.substring(0, ix < 0 ? 0 : ix));
							if (ns == null)
								ns = currentNamespace;
							if (ns == null)
								throw new ParseException(
										"unknown namespace for function " + qname
												+ " at " + print(node));
							if (!ns.getPrefix().equals(qname.substring(0, ix)))
								throw new ParseException("function namespace " + ns
										+ " should match module in " + qname
										+ " at " + print(node));
							Function f = new Function(node, new QName(ns, qname
									.substring(ix + 1)));
							currentFunction = f;
							scopeid = -1;
							declare(node, f, scopeid);
							List<Function> ff = functions.get(f.getName());
							if (ff == null)
								functions.put(f.getName(),
										ff = new LinkedList<Function>());
							ff.add(f);
							node.childrenAccept(this, data);
							break;
						case JJTVARNAME:
							if (!in(node, JJTFORBINDING, 0)
									&& !in(node, JJTLETBINDING, 0)
									&& !in(node, JJTVARDECL, 0)
									&& !in(node, JJTCATCHERRORLIST, 0)) {
								name = select(node, JJTQNAME);
								qname = name.m_value;
								ix = qname.indexOf(':');
								VarRef vr = new VarRef(node, new QName(namespaces
										.get(qname.substring(0, ix < 0 ? 0 : ix)),
										qname.substring(ix + 1)));
								Variable var = scope.lookupVariable(vr.getName());
								if (var != null)
									vr.setVariable(var);
								else {
									System.err.println("undeclared variable "
											+ vr.getName() + " at " + print(node));
									throw new ParseException("undeclared variable "
											+ vr.getName() + " at " + print(node));
								}
							}
							break;
						case JJTFUNCTIONCALL:
							name = select(node, JJTFUNCTIONQNAME);
							qname = name.m_value;
							ix = qname.indexOf(':');
							if (ix > 0
									&& currentNamespace != null
									&& qname.substring(0, ix).equals(
											currentNamespace.prefix))
								ns = currentNamespace;
							else
								ns = ix > 0 ? namespaces
										.get(qname.substring(0, ix))
										: Namespace.NULL;
							if (ns == null)
								throw new ParseException(
										"unknown namespace for function " + qname
												+ " at " + print(node));
							FunctionCall fr = new FunctionCall(node, new QName(ns,
									qname.substring(ix + 1)));
							currentFunctionCall = fr;
							node.childrenAccept(this, data);
							List<Function> fff = functions.get(fr.getName());
							f = null;
							if (fff != null)
								for (Function x : fff)
									if (x.arguments.size() == fr.arguments.size())
										f = x;
							if (f == null && fff != null)
								f = fff.get(0);
							if (f == null) {
								if (!defaultFunctions.contains(qname) && defaultNamespaces
										.get(fr.getName().namespace.prefix) == null)
									System.err.println("unresolved function " + fr);
							} else {
								fr.setFunction(f);
								if (f != null) {
									if (f.arguments.size() > fr.arguments.size())
										throw new ParseException(
												"too few args, expected "
														+ f.arguments.size()
														+ " but got "
														+ fr.arguments.size()
														+ " at " + qname + ", "
														+ print(node));
									else if (f.arguments.size() < fr.arguments
											.size())
										throw new ParseException(
												"too many args, expected "
														+ f.arguments.size()
														+ " but got "
														+ fr.arguments.size()
														+ " at " + qname + ", "
														+ print(node));
								}
							}
							break;
						case JJTPARAM:
							name = select(node, JJTQNAME);
							qname = name.m_value;
							ix = qname.indexOf(':');
							v = new Variable(node, new QName(namespaces.get(qname
									.substring(0, ix < 0 ? 0 : ix)), qname
											.substring(ix + 1)));
							scopeid = JJTFUNCTIONDECL;
							declare(node, v, scopeid);
							type = select(node, JJTTYPEDECLARATION);
							if (type != null) {
							}
							currentFunction.addArgument(v);
							break;
						case JJTARGUMENT:
							currentFunctionCall.addArgument(node);
							break;
						case JJTMODULE:
							currentNamespace = null;
						default:
							node.childrenAccept(this, data);

					}
				} catch (ParseException e) {
					throw new RuntimeException(e);
				} finally {
					scope = scope.getParent();
				}
				return data;
			}
		}, null);
	}
}
