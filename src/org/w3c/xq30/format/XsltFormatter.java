package org.w3c.xq30.format;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.*;

import org.w3c.dom.*;

/**
 * XSLT/XML formatter with XSLT-specific indentation rules.
 * <p>
 * Handles:
 * <ul>
 *   <li>Consistent indentation (2 spaces by default)</li>
 *   <li>XSLT namespace-aware formatting</li>
 *   <li>Preserves text content in xsl:text elements</li>
 *   <li>Short empty elements self-close</li>
 *   <li>Attributes on a single line for simple elements</li>
 * </ul>
 */
public class XsltFormatter {

    private static final String XSLT_NS = "http://www.w3.org/1999/XSL/Transform";
    private static final String DEFAULT_INDENT = "  ";

    public static String format(String source) {
        return format(source, 2);
    }

    public static String format(String source, int indentSize) {
        try {
            String indent = " ".repeat(indentSize);
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            // Disable external entities for security
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", false);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);

            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(new org.xml.sax.InputSource(new StringReader(source)));
            doc.normalize();

            StringBuilder sb = new StringBuilder();

            // XML declaration
            if (source.startsWith("<?xml")) {
                sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
            }

            // Process document
            Element root = doc.getDocumentElement();
            emitNode(root, sb, "", indent, false);
            sb.append("\n");

            return sb.toString();
        } catch (Exception e) {
            // If parsing fails, return source unchanged
            return source;
        }
    }

    private static void emitNode(Node node, StringBuilder sb, String prefix,
                                  String indent, boolean preserveSpace) {
        switch (node.getNodeType()) {
            case Node.ELEMENT_NODE:
                emitElement((Element) node, sb, prefix, indent, preserveSpace);
                break;
            case Node.TEXT_NODE:
                emitText((Text) node, sb, prefix, preserveSpace);
                break;
            case Node.COMMENT_NODE:
                emitComment((Comment) node, sb, prefix);
                break;
            case Node.PROCESSING_INSTRUCTION_NODE:
                ProcessingInstruction pi = (ProcessingInstruction) node;
                sb.append(prefix).append("<?").append(pi.getTarget());
                if (pi.getData() != null && !pi.getData().isEmpty()) {
                    sb.append(" ").append(pi.getData());
                }
                sb.append("?>");
                break;
            case Node.CDATA_SECTION_NODE:
                sb.append(prefix).append("<![CDATA[")
                  .append(((CDATASection) node).getData())
                  .append("]]>");
                break;
        }
    }

    private static void emitElement(Element elem, StringBuilder sb, String prefix,
                                     String indent, boolean preserveSpace) {
        String tagName = elem.getTagName();
        boolean isXslt = XSLT_NS.equals(elem.getNamespaceURI());

        // Check xml:space="preserve" or xsl:text
        boolean preserve = preserveSpace ||
            "preserve".equals(elem.getAttribute("xml:space")) ||
            (isXslt && "text".equals(elem.getLocalName()));

        sb.append(prefix).append("<").append(tagName);

        // Attributes
        NamedNodeMap attrs = elem.getAttributes();
        if (attrs.getLength() > 0) {
            if (attrs.getLength() <= 3) {
                // Short: inline attributes
                for (int i = 0; i < attrs.getLength(); i++) {
                    Attr attr = (Attr) attrs.item(i);
                    sb.append(" ").append(attr.getName()).append("=\"")
                      .append(escapeAttr(attr.getValue())).append("\"");
                }
            } else {
                // Many attributes: one per line, aligned
                String attrIndent = prefix + " ".repeat(tagName.length() + 2);
                for (int i = 0; i < attrs.getLength(); i++) {
                    Attr attr = (Attr) attrs.item(i);
                    if (i == 0) {
                        sb.append(" ");
                    } else {
                        sb.append("\n").append(attrIndent);
                    }
                    sb.append(attr.getName()).append("=\"")
                      .append(escapeAttr(attr.getValue())).append("\"");
                }
            }
        }

        // Children
        NodeList children = elem.getChildNodes();
        if (!hasSignificantChildren(children)) {
            sb.append("/>");
        } else if (preserve) {
            sb.append(">");
            for (int i = 0; i < children.getLength(); i++) {
                emitNode(children.item(i), sb, "", indent, true);
            }
            sb.append("</").append(tagName).append(">");
        } else if (hasOnlyTextContent(children)) {
            sb.append(">");
            sb.append(escapeText(getTextContent(children).trim()));
            sb.append("</").append(tagName).append(">");
        } else {
            sb.append(">");
            String childPrefix = prefix + indent;
            for (int i = 0; i < children.getLength(); i++) {
                Node child = children.item(i);
                if (child.getNodeType() == Node.TEXT_NODE) {
                    String text = child.getTextContent().trim();
                    if (!text.isEmpty()) {
                        sb.append("\n").append(childPrefix).append(escapeText(text));
                    }
                } else {
                    sb.append("\n");
                    emitNode(child, sb, childPrefix, indent, false);
                }
            }
            sb.append("\n").append(prefix).append("</").append(tagName).append(">");
        }
    }

    private static void emitText(Text text, StringBuilder sb, String prefix, boolean preserveSpace) {
        String content = text.getTextContent();
        if (preserveSpace) {
            sb.append(content);
        } else {
            String trimmed = content.trim();
            if (!trimmed.isEmpty()) {
                sb.append(prefix).append(escapeText(trimmed));
            }
        }
    }

    private static void emitComment(Comment comment, StringBuilder sb, String prefix) {
        String data = comment.getData();
        if (data.contains("\n")) {
            sb.append(prefix).append("<!--").append(data).append("-->");
        } else {
            sb.append(prefix).append("<!-- ").append(data.trim()).append(" -->");
        }
    }

    // --- Helpers ---

    private static boolean hasSignificantChildren(NodeList children) {
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child.getNodeType() != Node.TEXT_NODE) return true;
            if (!child.getTextContent().trim().isEmpty()) return true;
        }
        return false;
    }

    private static boolean hasOnlyTextContent(NodeList children) {
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i).getNodeType() != Node.TEXT_NODE) return false;
        }
        return true;
    }

    private static String getTextContent(NodeList children) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < children.getLength(); i++) {
            sb.append(children.item(i).getTextContent());
        }
        return sb.toString();
    }

    private static String escapeAttr(String value) {
        return value.replace("&", "&amp;").replace("\"", "&quot;")
                    .replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String escapeText(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
