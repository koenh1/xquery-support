package org.w3c.xq30;

/**
 * A diagnostic produced by {@link XParseTree#resolve} or {@link XQueryValidator}.
 */
public class XQueryError {

    public enum Severity { ERROR, WARNING }

    private final String file;
    private final int line;
    private final int column;
    private final Severity severity;
    private final String message;

    public XQueryError(String file, int line, int column, Severity severity, String message) {
        this.file     = file;
        this.line     = line;
        this.column   = column;
        this.severity = severity;
        this.message  = message;
    }

    /** Convenience constructor when location is unknown. */
    public XQueryError(Severity severity, String message) {
        this(null, 0, 0, severity, message);
    }

    public String getFile()     { return file; }
    public int    getLine()     { return line; }
    public int    getColumn()   { return column; }
    public Severity getSeverity() { return severity; }
    public String getMessage()  { return message; }

    /** Returns a compact {@code file:line:col: severity: message} string. */
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        if (file != null) {
            sb.append(file);
            if (line > 0) {
                sb.append(':').append(line);
                if (column > 0) sb.append(':').append(column);
            }
            sb.append(": ");
        }
        sb.append(severity.name().toLowerCase()).append(": ").append(message);
        return sb.toString();
    }
}
