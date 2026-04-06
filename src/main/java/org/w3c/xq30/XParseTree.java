package org.w3c.xq30;

import static org.w3c.xq30.XParserTreeConstants.*;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.StringReader;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

import java.util.Properties;
import java.util.Set;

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
		List<XQueryError> errors = resolve(rootNode);
		for (XQueryError e : errors) {
			System.err.println(e);
		}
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

	/**
	 * Parse a module from the given content string and add it to the internal
	 * root node, making it available for {@link #resolve}. The {@code moduleName}
	 * string is used as the logical module identifier (typically a path relative
	 * to the module root).
	 */
	public SimpleNode parseModuleInto(String moduleName, String content) throws ParseException {
		XParser parser = new XParser(moduleName, new StringReader(content));
		SimpleNode module = parser.START();
		rootNode.jjtAddChild(module, rootNode.jjtGetNumChildren());
		return module;
	}

	/** Exposes the internal root node for {@link XQueryValidator}. */
	public SimpleNode getRootNode() {
		return rootNode;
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

	private SimpleNode rootNode = new SimpleNode(-1);

	private static class Scoped {
		private final SimpleNode node;

		public int hashCode() {
			return node.id;
		}

		public boolean equals(Object o) {
			if (o instanceof Scoped) {
				return ((Scoped) o).node.id == node.id;
			}
			return false;
		}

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
			return uri == null ? 0 : uri.hashCode();
		}

		@Override
		public boolean equals(Object obj) {
			if (!(obj instanceof Namespace)) return false;
			Namespace other = (Namespace) obj;
			if (uri == null) return other.uri == null;
			return uri.equals(other.uri);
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
			this.namespace = namespace != null ? namespace : Namespace.NULL;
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
			return (namespace == null ? 0 : namespace.hashCode()) * 31 + localName.hashCode();
		}

		@Override
		public boolean equals(Object obj) {
			if (this == obj) return true;
			if (obj == null) return false;
			if (getClass() != obj.getClass()) return false;
			QName other = (QName) obj;
			if (!localName.equals(other.localName)) return false;
			if (namespace == null) return other.namespace == null;
			return namespace.equals(other.namespace);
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
		/**
		 * Number of required (non-optional) parameters. Calls must supply at
		 * least {@code minArity} arguments and at most {@code arguments.size()}.
		 * For regular user-defined functions all params are required, so
		 * {@code minArity == arguments.size()}.
		 */
		protected int minArity = 0;
		/**
		 * When {@code true} this function accepts any number of arguments
		 * beyond {@code minArity} (like {@code fn:concat}). The upper-arity
		 * check is suppressed; only the lower bound ({@code minArity}) is
		 * enforced.
		 */
		protected boolean variadic = false;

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
			minArity++; // regular params via addArgument are always required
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

		/**
		 * Two Function objects are equal when they have the same qualified name
		 * and the same arity (arguments.size()). This allows the HashSet in
		 * collectDeclarations to detect same-name/same-arity duplicates while
		 * still permitting overloads with different arities to coexist.
		 */
		@Override
		public boolean equals(Object obj) {
			if (this == obj)
				return true;
			if (!(obj instanceof Function))
				return false;
			Function other = (Function) obj;
			return name.equals(other.name) && arguments.size() == other.arguments.size();
		}

		@Override
		public int hashCode() {
			return name.hashCode() * 31 + arguments.size();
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

	private static SimpleNode ancestorOrSelf(SimpleNode node, int type) {
		while (node != null) {
			if (node.id == type)
				return node;
			node = (SimpleNode) node.parent;
		}
		return null;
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
			Scope scope = this;
			while (scope != null) {
				Variable v = scope.vars.get(name);
				if (v != null)
					return v;
				if (scope == scope.parent)
					break;
				scope = scope.parent;
			}
			return null;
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
	protected boolean warnRedeclareVariables = false;
	protected boolean warnBareFunctions = false;
	protected boolean warnBareVariables = false;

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

	/**
	 * Load additional namespace prefix→URI mappings from a properties file,
	 * treating them as "known" namespaces (functions in these namespaces will
	 * not generate "unresolved function" warnings).
	 *
	 * @param catalogFile path to a {@code prefix=uri} properties file
	 */
	public void loadCatalog(java.nio.file.Path catalogFile) {
		Properties p = new Properties();
		try (java.io.Reader r = java.nio.file.Files.newBufferedReader(catalogFile)) {
			p.load(r);
		} catch (IOException e) {
			System.err.println("warning: cannot load catalog " + catalogFile + ": " + e.getMessage());
			return;
		}
		for (Entry<Object, Object> e : p.entrySet())
			defaultNamespaces.put(e.getKey().toString(),
					new Namespace(e.getValue().toString(), e.getKey().toString()));
	}

	/**
	 * Load catalog XQY files from the classpath (at {@code catalog/<prefix>.xqy})
	 * for every namespace prefix registered in {@code defaultNamespaces}.
	 *
	 * <p>
	 * Each catalog file is parsed via {@link #parseModuleInto} and its
	 * function declarations are registered into the shared tree so they are
	 * available to {@link #resolve} for arity checking and unresolved-function
	 * suppression. Files that are missing or fail to parse are silently skipped.
	 *
	 * <p>
	 * This is called automatically during {@link XQueryValidator#validate}
	 * before user modules are loaded.
	 */
	public void loadCatalogResources() {
		ClassLoader cl = getClass().getClassLoader();
		for (String prefix : defaultNamespaces.keySet()) {
			String resourcePath = "catalog/" + prefix + ".xqy";
			try (InputStream in = cl.getResourceAsStream(resourcePath)) {
				if (in == null)
					continue;
				String content = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
				try {
					parseModuleInto("catalog:" + prefix, content);
				} catch (ParseException e) {
					System.err.println("warning: failed to parse catalog resource "
							+ resourcePath + ": " + e.getMessage());
				}
			} catch (IOException e) {
				System.err.println("warning: cannot read catalog resource "
						+ resourcePath + ": " + e.getMessage());
			}
		}
	}

	/**
	 * Returns {@code true} if the given namespace URI is already known to the
	 * catalog (i.e. a namespace with exactly that URI has been registered via
	 * the default namespaces or an explicit {@link #loadCatalog} call).
	 *
	 * <p>
	 * Used by the validator to distinguish between modules whose source is
	 * not found but whose namespace is covered by the catalog (benign: catalog
	 * defines the functions) versus modules that are truly unknown (should
	 * produce an error).
	 *
	 * @param uri the namespace URI to look up
	 * @return {@code true} iff the URI is present in the registered namespaces
	 */
	public boolean hasKnownNamespaceUri(String uri) {
		if (uri == null || uri.isBlank())
			return false;
		for (Namespace ns : defaultNamespaces.values()) {
			if (uri.equals(ns.getUri()))
				return true;
		}
		return false;
	}

	/**
	 * Walk the given root AST and resolve all variable references and function
	 * calls. Returns a list of {@link XQueryError}s describing any unresolved
	 * references or other resolution-time issues. Never throws.
	 *
	 * <p>
	 * Uses a two-pass strategy:
	 * <ol>
	 * <li><b>Declaration pass</b> — registers all namespaces, module-level
	 * variables, and function declarations from every module in the tree
	 * into shared maps before any call-sites are checked.</li>
	 * <li><b>Reference pass</b> — walks the full tree checking variable
	 * references and function calls against the pre-populated maps.</li>
	 * </ol>
	 */
	public List<XQueryError> resolve(SimpleNode module) {
		final Map<String, Namespace> namespaces = new HashMap<>();
		namespaces.put("", Namespace.NULL);
		namespaces.putAll(defaultNamespaces);

		final List<XQueryError> errors = new ArrayList<>();
		final Map<QName, Set<Function>> functions = new HashMap<>();

		// ── Pass 1: collect all namespace decls, module-level vars and function decls
		// ──
		collectDeclarations(module, namespaces, functions, errors);

		// ── Pass 2: check references ──
		module.jjtAccept(new XParserVisitor() {

			private void declare(SimpleNode node, Variable v, int root) {
				Variable vv = scope.lookupVariable(v.getName());
				if (vv != null && !vv.getName().localName.equals("_")) {
					if (warnRedeclareVariables)
						errors.add(new XQueryError(
								nodeFile(node), node.beginLine, node.beginColumn,
								XQueryError.Severity.WARNING,
								"redeclaration of " + v.getName()));
					if (root == JJTMODULE) {
						errors.add(new XQueryError(
								nodeFile(node), node.beginLine, node.beginColumn,
								XQueryError.Severity.ERROR,
								"duplicate module-level variable " + v.getName()));
						return; // do not re-add
					}
				}
				Scope s = scope;
				while (s != null && s.getNode().id != root)
					s = s.getParent();
				if (s != null)
					s.add(v);
			}

			private void declare(SimpleNode node, Function f, int root) {
				Function vv = scope.lookupFunction(f.getName());
				if (vv != null) {
					errors.add(new XQueryError(
							nodeFile(node), node.beginLine, node.beginColumn,
							XQueryError.Severity.WARNING,
							"redeclaration of function " + f.getName()));
					if (root == JJTMODULE)
						return; // do not re-add
				}
				Scope s = scope;
				while (s != null && s.getNode().id != root)
					s = s.getParent();
				if (s != null)
					s.add(f);
			}

			@Override
			public Object visit(SimpleNode node, Object data) {
				scope = new Scope(scope, node);
				// Shared locals for the switch block (avoids duplicate-variable errors across
				// cases)
				SimpleNode name;
				SimpleNode uri;
				Namespace ns;
				String qname;
				int ix;
				Variable v;
				int scopeid;
				try {
					switch (node.id) {
						case JJTMODULEDECL:
							name = select(node, JJTNCNAME);
							uri = select(node, JJTURILITERAL, JJTSTRINGLITERAL);
							currentNamespace = new Namespace(uri.m_value, name.m_value);
							break;
						case JJTMODULEIMPORT:
							// Namespaces already registered in pass 1; re-register here
							// so the local namespace map in scope is also populated
							name = select(node, JJTNCNAME);
							uri = select(node, JJTURILITERAL, JJTSTRINGLITERAL);
							ns = new Namespace(uri.m_value, name.m_value);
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
							qname = name.m_value;
							ix = qname.indexOf(':');
							if (ix < 0) {
								if (node.id == JJTVARDECL) {
									ns = findCurrentModuleNs(node);
									if (ns != null && warnBareVariables)
										errors.add(new XQueryError(
												nodeFile(node), node.beginLine, node.beginColumn,
												XQueryError.Severity.WARNING,
												"no namespace prefix for variable " + qname));
									if (ns == null)
										ns = Namespace.NULL;
								} else {
									// Local let/for bindings always use no-namespace (Namespace.NULL).
									// Only module-level declare variable takes the module namespace —
									// that happens in pass 1 (JJTVARDECL is skipped at declaration
									// time in pass 2 anyway).
									ns = Namespace.NULL;
								}
							} else {
								ns = namespaces.get(qname.substring(0, ix));
								if (ns == null)
									errors.add(new XQueryError(
											nodeFile(node), node.beginLine, node.beginColumn,
											XQueryError.Severity.ERROR,
											"unknown namespace prefix for variable " + qname));
							}

							v = new Variable(node, new QName(ns,
									qname.substring(ix + 1)));
							scopeid = JJTMODULE;
							if (node.id == JJTLETBINDING || node.id == JJTFORBINDING)
								scopeid = JJTFLWOREXPR11;
							// Module-level vars (JJTVARDECL) were pre-registered in pass 1;
							// only declare let/for bindings here to avoid "duplicate" errors
							if (node.id != JJTVARDECL)
								declare(node, v, scopeid);
							// Also declare the positional variable ( in "for at in ...")
							if (node.id == JJTFORBINDING) {
								SimpleNode posVar = select(node, JJTPOSITIONALVAR);
								if (posVar != null) {
									SimpleNode posName = select(posVar, JJTVARNAME, JJTQNAME);
									if (posName != null) {
										String posQname = posName.m_value;
										int posIx = posQname.indexOf(':');
										Namespace posNs = namespaces.getOrDefault(
												posQname.substring(0, posIx < 0 ? 0 : posIx),
												Namespace.NULL);
										Variable posV = new Variable(posVar, new QName(
												posNs, posQname.substring(posIx + 1)));
										declare(posVar, posV, JJTFLWOREXPR11);
									}
								}
							}
							node.childrenAccept(this, data);
							break;
						case JJTQUANTIFIEDEXPR:
							// "some $x in E satisfies F" / "every $x in E satisfies F"
							// Each VarName child that immediately follows "some"/"every"
							// or a comma is a quantifier-bound variable — register it
							// in scope so the satisfies expression can reference it.
							for (int qi = 0; qi < node.jjtGetNumChildren(); qi++) {
								SimpleNode qchild = node.getChild(qi);
								if (qchild.getId() == JJTVARNAME) {
									// VarName → EQName (JJTQNAME child) holds m_value
									SimpleNode qnameNode = select(qchild, JJTQNAME);
									String vqname = qnameNode != null ? qnameNode.m_value : qchild.m_value;
									if (vqname == null) continue;
									int vix = vqname.indexOf(':');
									Namespace vns = (vix < 0) ? Namespace.NULL
											: namespaces.getOrDefault(vqname.substring(0, vix), Namespace.NULL);
									Variable qv = new Variable(qchild,
											new QName(vns, vqname.substring(vix + 1)));
									declare(qchild, qv, JJTQUANTIFIEDEXPR);
								}
							}
							node.childrenAccept(this, data);
							break;
						case JJTINLINEFUNCTIONEXPR:
							currentFunction = new AnonymousFunction(node);
							break;
						case JJTFUNCTIONDECL:
							// Body visited for scope/param resolution; function itself
							// was already registered in pass 1.
							// Bare-name functions (ix < 0, e.g. "declare function hello2(...)")
							// are registered with Namespace.NULL in pass 1 — use the same here.
							name = select(node, JJTFUNCTIONQNAME);
							qname = name.m_value;
							ix = qname.indexOf(':');
							if (ix < 0) {
								ns = Namespace.NULL;
							} else {
								ns = namespaces.get(qname.substring(0, ix));
								if (ns == null)
									ns = currentNamespace;
								if (ns == null)
									break; // unknown namespace, error already reported in pass 1
							}
						{ // block to allow local Function f
							Function f = new Function(node, new QName(ns, qname.substring(ix + 1)));
							currentFunction = f;
							scopeid = -1;
							// Use pre-populated scope entry from pass 1 to avoid duplicates;
							// only add params via childrenAccept below
							node.childrenAccept(this, data);
						}
							break;
						case JJTVARNAME:
							if (!in(node, JJTFORBINDING, 0)
									&& !in(node, JJTLETBINDING, 0)
									&& !in(node, JJTVARDECL, 0)
									&& !in(node, JJTCATCHERRORLIST, 0)
									&& !in(node, JJTPOSITIONALVAR, 0)
									&& !in(node, JJTCASECLAUSE, 0)
									// Binding-position VarName in quantified expr (direct parent is QuantifiedExpr)
									&& !(node.getParent() != null && node.getParent().getId() == JJTQUANTIFIEDEXPR)) {
								name = select(node, JJTQNAME);
								qname = name.m_value;
								ix = qname.indexOf(':');
								Namespace refNs;
								if (ix < 0) {
									// Bare-name reference: in a library module, try the module
									// namespace first (for module-level vars declared without prefix).
									// Fall back to Namespace.NULL for local let/for bindings and params.
									refNs = (currentNamespace != null) ? currentNamespace : Namespace.NULL;
								} else {
									refNs = namespaces.get(qname.substring(0, ix));
								}
								VarRef vr = new VarRef(node, new QName(refNs, qname.substring(ix + 1)));
								Variable var = scope.lookupVariable(vr.getName());
								// Fallback: if not found via module namespace, try Namespace.NULL
								// (covers function params and let bindings which are always unnamespaced)
								if (var == null && ix < 0 && currentNamespace != null) {
									VarRef vrNull = new VarRef(node, new QName(Namespace.NULL, qname));
									Variable varNull = scope.lookupVariable(vrNull.getName());
									if (varNull != null) { var = varNull; vr = vrNull; }
								}
								if (var != null) {
									vr.setVariable(var);
								} else {
									errors.add(new XQueryError(
											nodeFile(node), node.beginLine, node.beginColumn,
											XQueryError.Severity.ERROR,
											"undeclared variable $" + vr.getName()));
								}
							}
							break;
						case JJTCASECLAUSE: {
							// typeswitch(...) case as T return ... — declare into this clause's scope
							// Grammar: CaseClause → ["$" VarName() "as"] SequenceTypeUnion() "return"
							// ExprSingle()
							SimpleNode caseVarName = select(node, JJTVARNAME);
							if (caseVarName != null) {
								SimpleNode caseQn = select(caseVarName, JJTQNAME);
								String caseQname = caseQn != null ? caseQn.m_value : caseVarName.m_value;
								if (caseQname != null) {
									int caseIx = caseQname.indexOf(':');
									Variable caseVar = new Variable(caseVarName, new QName(
											namespaces.getOrDefault(caseQname.substring(0, caseIx < 0 ? 0 : caseIx),
													Namespace.NULL),
											caseQname.substring(caseIx + 1)));
									scope.add(caseVar);
								}
							}
							node.childrenAccept(this, data);
							break;
						}
						case JJTFUNCTIONCALL:
							name = select(node, JJTFUNCTIONQNAME);
							qname = name.m_value;
							ix = qname.indexOf(':');
							if (ix > 0 && currentNamespace != null
									&& qname.substring(0, ix).equals(currentNamespace.prefix))
								ns = currentNamespace;
							else
								ns = ix > 0 ? namespaces.get(qname.substring(0, ix)) : Namespace.NULL;
							if (ns == null) {
								errors.add(new XQueryError(
										nodeFile(node), node.beginLine, node.beginColumn,
										XQueryError.Severity.ERROR,
										"unknown namespace prefix for function " + qname));
							} else {
								{ // block to allow local FunctionCall fr
									FunctionCall fr = new FunctionCall(node, new QName(ns, qname.substring(ix + 1)));
									FunctionCall savedFc = currentFunctionCall;
									currentFunctionCall = fr;
									node.childrenAccept(this, data);
									currentFunctionCall = savedFc;
									int callArity = fr.arguments.size();
									Set<Function> fff = functions.get(fr.getName());
									Function fMatch = null;
									if (fff != null) {
										// Prefer the overload whose arity range contains the call arity
										for (Function x : fff) {
											if (callArity >= x.minArity && (x.variadic || callArity <= x.arguments.size())) {
												fMatch = x;
												break;
											}
										}
										// Fallback: best-effort with first overload for error reporting
										if (fMatch == null)
											fMatch = fff.iterator().next();
									}
									if (fMatch == null) {
										String prefix = fr.getName().namespace.prefix;
										if (defaultNamespaces.get(prefix.equals("") ? "fn" : prefix) == null) {
											errors.add(new XQueryError(
													nodeFile(node), node.beginLine, node.beginColumn,
													XQueryError.Severity.ERROR,
													"unresolved function " + qname));
										}
									} else {
										fr.setFunction(fMatch);
										if (callArity < fMatch.minArity) {
											String minStr = fMatch.minArity == fMatch.arguments.size()
													? String.valueOf(fMatch.minArity)
													: "at least " + fMatch.minArity;
											errors.add(new XQueryError(
													nodeFile(node), node.beginLine, node.beginColumn,
													XQueryError.Severity.ERROR,
													"too few arguments for " + qname + ": expected "
															+ minStr + " but got " + callArity));
										} else if (!fMatch.variadic && callArity > fMatch.arguments.size()) {
											String maxStr = fMatch.minArity == fMatch.arguments.size()
													? String.valueOf(fMatch.arguments.size())
													: "at most " + fMatch.arguments.size();
											errors.add(new XQueryError(
													nodeFile(node), node.beginLine, node.beginColumn,
													XQueryError.Severity.ERROR,
													"too many arguments for " + qname + ": expected "
															+ maxStr + " but got " + callArity));
										}
									}
								}
							}
							break;
						case JJTPARAM:
							name = select(node, JJTQNAME);
							qname = name.m_value;
							ix = qname.indexOf(':');
							v = new Variable(node, new QName(
									namespaces.get(qname.substring(0, ix < 0 ? 0 : ix)),
									qname.substring(ix + 1)));
							scopeid = JJTFUNCTIONDECL;
							declare(node, v, scopeid);
							if (currentFunction != null)
								currentFunction.addArgument(v);
							break;
						case JJTARGUMENTLIST: {
							// ArgumentList is a child of both JJTFUNCTIONCALL (named calls)
							// and PostfixExpr (dynamic invocations: (1,2), (fn)(x), etc.).
							//
							// For named calls, the JJTFUNCTIONCALL case already saves/restores
							// currentFunctionCall around childrenAccept — we must not interfere.
							//
							// For dynamic invocations there is no such management, so inner
							// JJTARGUMENTs would wrongly be counted against any outer named call.
							// Null currentFunctionCall only when the parent is NOT JJTFUNCTIONCALL.
							SimpleNode alParent = node.getParent();
							if (alParent != null && alParent.id == JJTFUNCTIONCALL) {
								node.childrenAccept(this, data);
							} else {
								FunctionCall savedFcForList = currentFunctionCall;
								currentFunctionCall = null;
								node.childrenAccept(this, data);
								currentFunctionCall = savedFcForList;
							}
							break;
						}
						case JJTARGUMENT:
							if (currentFunctionCall != null)
								currentFunctionCall.addArgument(node);
							node.childrenAccept(this, data);
							break;
						case JJTCATCHCLAUSE: {
							// catch () { body } — declare into this clause's scope.
							// Grammar: CatchClause → CatchErrorList → VarName
							// (VarRef is #void so it is not an AST node; the VarName appears directly
							// as a child of CatchErrorList in the "()" form.)
							SimpleNode errorList = select(node, JJTCATCHERRORLIST);
							if (errorList != null) {
								SimpleNode varName = select(errorList, JJTVARNAME);
								if (varName != null) {
									SimpleNode qn = select(varName, JJTQNAME);
									String catchQname = qn != null ? qn.m_value : varName.m_value;
									if (catchQname != null) {
										int catchIx = catchQname.indexOf(':');
										Variable catchVar = new Variable(varName, new QName(
												namespaces.get(catchQname.substring(0, catchIx < 0 ? 0 : catchIx)),
												catchQname.substring(catchIx + 1)));
										// Declare in the catch clause's own scope
										scope.add(catchVar);
									}
								}
							}
							node.childrenAccept(this, data);
							break;
						}
						case JJTMODULE:
							currentNamespace = null;
						default:
							node.childrenAccept(this, data);
					}
				} catch (Exception e) {
					// Collect unexpected errors rather than propagating
					errors.add(new XQueryError(
							nodeFile(node), node.beginLine, node.beginColumn,
							XQueryError.Severity.ERROR,
							e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
				} finally {
					scope = scope.getParent();
				}
				return data;
			}
		}, null);
		return errors;
	}

	private Namespace findCurrentModuleNs(SimpleNode node) {
		while (node != null) {
			if (node.id == JJTLIBRARYMODULE) {
				SimpleNode moduleDecl = select(node, JJTMODULEDECL);
				SimpleNode name = select(moduleDecl, JJTNCNAME);
				SimpleNode uri = select(moduleDecl, JJTURILITERAL, JJTSTRINGLITERAL);
				if (name != null && uri != null) {
					return new Namespace(uri.m_value, name.m_value);
				}
			}
			node = (SimpleNode) node.parent;
		}
		return null;
	}

	/**
	 * Declaration pre-pass: walk the combined module tree and register all
	 * namespace declarations, module-level variable declarations, and function
	 * declarations into the shared maps. This must run before the
	 * reference-checking visitor so that cross-module references can be resolved
	 * regardless of the order the modules appear in the combined tree.
	 */
	private void collectDeclarations(SimpleNode root,
			Map<String, Namespace> namespaces,
			Map<QName, Set<Function>> functions,
			List<XQueryError> errors) {

		// Transient module-level namespace (reset per Module node)

		root.jjtAccept(new XParserVisitor() {
			@Override
			public Object visit(SimpleNode node, Object data) {
				try {
					switch (node.id) {
						case JJTMODULEDECL: {
							SimpleNode name = select(node, JJTNCNAME);
							SimpleNode uri = select(node, JJTURILITERAL, JJTSTRINGLITERAL);
							if (name != null && uri != null) {
								namespaces.put(name.m_value, new Namespace(uri.m_value, name.m_value));
							}
							break;
						}
						case JJTMODULEIMPORT: {
							SimpleNode name = select(node, JJTNCNAME);
							SimpleNode uri = select(node, JJTURILITERAL, JJTSTRINGLITERAL);
							if (name != null && uri != null)
								namespaces.put(name.m_value, new Namespace(uri.m_value, name.m_value));
							break;
						}
						case JJTNAMESPACEDECL: {
							SimpleNode name = select(node, JJTNCNAME);
							SimpleNode uri = select(node, JJTURILITERAL, JJTSTRINGLITERAL);
							if (name != null && uri != null)
								namespaces.put(name.m_value, new Namespace(uri.m_value, name.m_value));
							break;
						}
						case JJTVARDECL: {
							SimpleNode name = select(node, JJTVARNAME, JJTQNAME);
							if (name == null)
								break;
							String qname = name.m_value;
							int ix = qname.indexOf(':');
							Namespace ns = ix < 0
									// Bare-name module-level variable: in MarkLogic, "declare variable $x"
									// in a library module is in the module namespace, so register
									// accordingly (accessible as $prefix:x from importing modules).
									// Fall back to Namespace.NULL for main modules (no module ns).
									? (findCurrentModuleNs(node) != null ? findCurrentModuleNs(node) : Namespace.NULL)
									: namespaces.getOrDefault(qname.substring(0, ix), Namespace.NULL);
							Variable v = new Variable(node, new QName(ns, qname.substring(ix + 1)));
							// Declare at module scope (root scope)
							scope.add(v);
							break;
						}
						case JJTFUNCTIONDECL: {
							SimpleNode name = select(node, JJTFUNCTIONQNAME);
							if (name == null)
								break;
							String qname = name.m_value;
							int ix = qname.indexOf(':');
							if (ix < 0 && warnBareFunctions) {
								errors.add(new XQueryError(
										nodeFile(node), node.beginLine, node.beginColumn,
										XQueryError.Severity.WARNING,
										"no namespace prefix for function " + qname));
							}
							Namespace ns = ix < 0 ? null : namespaces.get(qname.substring(0, ix));
							if (ns == null) {
								Namespace modNs = findCurrentModuleNs(node);
								ns = (modNs != null) ? modNs : Namespace.NULL;
							}
							if (ns == null && ix > 0) {
								errors.add(new XQueryError(
										nodeFile(node), node.beginLine, node.beginColumn,
										XQueryError.Severity.ERROR,
										"unknown namespace for function " + qname));
								break;
							}
							Function f = new Function(node, new QName(ns, qname.substring(ix + 1)));
							// Count parameters for arity
							countParams(node, f);
							if (!functions.computeIfAbsent(f.getName(), k -> new HashSet<>()).add(f)) {
								errors.add(new XQueryError(
										nodeFile(node), node.beginLine, node.beginColumn,
										XQueryError.Severity.ERROR,
										"duplicate function declaration " + qname));
							}
							// Also register in root scope for lookup by name
							scope.add(f);
							// Don't recurse into body for the pre-pass
							return data;
						}
						default:
							node.childrenAccept(this, data);
					}
				} catch (Exception e) {
					e.printStackTrace();
					// silently ignore pre-pass errors; main pass will report them
				}
				return data;
			}
		}, null);
	}

	/**
	 * Counts the JJTPARAM children of a JJTFUNCTIONDECL and adds them as arguments
	 * to {@code f}.
	 * Also sets {@code f.minArity} to the number of required (non-optional)
	 * parameters.
	 */
	private static void countParams(SimpleNode funcDecl, Function f) {
		for (int i = 0; i < funcDecl.jjtGetNumChildren(); i++) {
			SimpleNode child = funcDecl.getChild(i);
			if (child.getId() == JJTPARAMLIST) {
				// Params are under a ParamList node.
				// Children are ParamOrOptionalParam wrappers since grammar change.
				int numParams = child.jjtGetNumChildren();
				for (int j = 0; j < numParams; j++) {
					SimpleNode wrapper = child.getChild(j);
					boolean isOptional = isOptionalWrapper(wrapper);
					SimpleNode param = unwrapToParam(wrapper);
					if (param != null && param.getId() == JJTPARAM) {
						SimpleNode qn = select(param, JJTQNAME);
						if (qn != null) {
							int ix = qn.m_value.indexOf(':');
							String localName = qn.m_value.substring(ix + 1);
							// Convention: a catalog parameter named "$_" is a variadic
							// sentinel — the function accepts any number of additional
							// arguments beyond the preceding required ones. The sentinel
							// itself is not added to arguments and doesn't affect minArity.
							if ("_".equals(localName)) {
								f.variadic = true;
							} else {
								f.arguments.add(new Variable(param, new QName(localName)));
								if (!isOptional)
									f.minArity++;
							}
						}
					}
				}
				return; // found the param list, done
			}
			if (child.getId() == JJTPARAM) {
				// Fallback: direct Param child (grammar variant) — always required
				SimpleNode qn = select(child, JJTQNAME);
				if (qn != null) {
					int ix = qn.m_value.indexOf(':');
					String localName = qn.m_value.substring(ix + 1);
					if ("_".equals(localName)) {
						f.variadic = true;
					} else {
						f.arguments.add(new Variable(child, new QName(localName)));
						f.minArity++;
					}
				}
			}
		}
	}

	/**
	 * Returns true if the given ParamOrOptionalParam wrapper node contains an
	 * OptionalParam (i.e. the param was declared with the {@code [&#x24;p]}
	 * syntax).
	 */
	private static boolean isOptionalWrapper(SimpleNode node) {
		if (node.getId() == JJTPARAMOROPTIONALPARAM && node.jjtGetNumChildren() > 0) {
			return node.getChild(0).getId() == JJTOPTIONALPARAM;
		}
		if (node.getId() == JJTOPTIONALPARAM)
			return true;
		return false;
	}

	/**
	 * Unwrap a ParamOrOptionalParam (or OptionalParam) node down to the
	 * underlying Param node. Returns the node unchanged if it is already a
	 * Param, or null if neither match.
	 */
	private static SimpleNode unwrapToParam(SimpleNode node) {
		if (node.getId() == JJTPARAM)
			return node;
		// ParamOrOptionalParam → Param or OptionalParam
		if (node.getId() == JJTPARAMOROPTIONALPARAM && node.jjtGetNumChildren() > 0) {
			return unwrapToParam(node.getChild(0));
		}
		// OptionalParam → Param
		if (node.getId() == JJTOPTIONALPARAM && node.jjtGetNumChildren() > 0) {
			SimpleNode inner = node.getChild(0);
			if (inner.getId() == JJTPARAM)
				return inner;
		}
		return null;
	}

	/** Returns the parser's module name for an AST node, or null if unavailable. */
	private static String nodeFile(SimpleNode node) {
		return (node.parser != null) ? node.parser.getModuleName() : null;
	}
}
