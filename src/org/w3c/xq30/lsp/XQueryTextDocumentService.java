package org.w3c.xq30.lsp;

import org.eclipse.lsp4j.*;
import org.eclipse.lsp4j.services.TextDocumentService;
import org.w3c.xq30.format.AstXQueryFormatter;
import org.w3c.xq30.format.XsltFormatter;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles text document events and formatting requests.
 */
public class XQueryTextDocumentService implements TextDocumentService {

    private final XQueryLanguageServer server;
    private final Map<String, String> openDocuments = new ConcurrentHashMap<>();

    public XQueryTextDocumentService(XQueryLanguageServer server) {
        this.server = server;
    }

    // --- Document sync ---

    @Override
    public void didOpen(DidOpenTextDocumentParams params) {
        openDocuments.put(params.getTextDocument().getUri(),
                          params.getTextDocument().getText());
    }

    @Override
    public void didChange(DidChangeTextDocumentParams params) {
        // Full sync — last change is the full content
        List<TextDocumentContentChangeEvent> changes = params.getContentChanges();
        if (!changes.isEmpty()) {
            openDocuments.put(params.getTextDocument().getUri(),
                              changes.get(changes.size() - 1).getText());
        }
    }

    @Override
    public void didClose(DidCloseTextDocumentParams params) {
        openDocuments.remove(params.getTextDocument().getUri());
    }

    @Override
    public void didSave(DidSaveTextDocumentParams params) {
        // No-op
    }

    // --- Formatting ---

    @Override
    public CompletableFuture<List<? extends TextEdit>> formatting(DocumentFormattingParams params) {
        return CompletableFuture.supplyAsync(() -> {
            String uri = params.getTextDocument().getUri();
            String content = openDocuments.get(uri);
            if (content == null) return Collections.emptyList();

            int tabSize = params.getOptions().getTabSize();
            boolean insertSpaces = params.getOptions().isInsertSpaces();

            String formatted;
            if (isXQuery(uri)) {
                formatted = AstXQueryFormatter.format(content, tabSize, insertSpaces);
            } else if (isXslt(uri)) {
                formatted = XsltFormatter.format(content, tabSize);
            } else {
                return Collections.emptyList();
            }

            if (formatted.equals(content)) return Collections.emptyList();

            // Replace entire document
            int lineCount = content.split("\n", -1).length;
            String lastLine = content.substring(content.lastIndexOf('\n') + 1);
            TextEdit edit = new TextEdit(
                new Range(new Position(0, 0), new Position(lineCount, lastLine.length())),
                formatted
            );
            return List.of(edit);
        });
    }

    @Override
    public CompletableFuture<List<? extends TextEdit>> rangeFormatting(DocumentRangeFormattingParams params) {
        // For now, delegate to full document formatting
        DocumentFormattingParams fullParams = new DocumentFormattingParams(
            params.getTextDocument(), params.getOptions()
        );
        return formatting(fullParams);
    }

    // --- Helpers ---

    private static boolean isXQuery(String uri) {
        String lower = uri.toLowerCase();
        return lower.endsWith(".xq") || lower.endsWith(".xquery") || lower.endsWith(".xqm")
            || lower.endsWith(".xql") || lower.endsWith(".xqy");
    }

    private static boolean isXslt(String uri) {
        String lower = uri.toLowerCase();
        return lower.endsWith(".xsl") || lower.endsWith(".xslt") || lower.endsWith(".xml");
    }
}
