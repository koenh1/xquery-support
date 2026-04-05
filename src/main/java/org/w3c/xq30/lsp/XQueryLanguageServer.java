package org.w3c.xq30.lsp;

import org.eclipse.lsp4j.*;
import org.eclipse.lsp4j.services.*;

import java.util.concurrent.CompletableFuture;

/**
 * LSP Language Server implementation for XQuery and XSLT.
 * Provides document formatting capabilities.
 */
public class XQueryLanguageServer implements LanguageServer, LanguageClientAware {

    private LanguageClient client;
    private final XQueryTextDocumentService textDocumentService;
    private final XQueryWorkspaceService workspaceService;
    private int exitCode = 1;

    public XQueryLanguageServer() {
        this.textDocumentService = new XQueryTextDocumentService(this);
        this.workspaceService = new XQueryWorkspaceService();
    }

    @Override
    public CompletableFuture<InitializeResult> initialize(InitializeParams params) {
        ServerCapabilities capabilities = new ServerCapabilities();

        // Document formatting
        capabilities.setDocumentFormattingProvider(true);
        capabilities.setDocumentRangeFormattingProvider(true);

        // Text document sync — we need full content for formatting
        TextDocumentSyncOptions syncOptions = new TextDocumentSyncOptions();
        syncOptions.setOpenClose(true);
        syncOptions.setChange(TextDocumentSyncKind.Full);
        capabilities.setTextDocumentSync(syncOptions);

        ServerInfo serverInfo = new ServerInfo("XQuery/XSLT Language Server", "1.0.0");

        return CompletableFuture.completedFuture(new InitializeResult(capabilities, serverInfo));
    }

    @Override
    public CompletableFuture<Object> shutdown() {
        exitCode = 0;
        return CompletableFuture.completedFuture(null);
    }

    @Override
    public void exit() {
        System.exit(exitCode);
    }

    @Override
    public TextDocumentService getTextDocumentService() {
        return textDocumentService;
    }

    @Override
    public WorkspaceService getWorkspaceService() {
        return workspaceService;
    }

    @Override
    public void connect(LanguageClient client) {
        this.client = client;
    }

    public LanguageClient getClient() {
        return client;
    }
}
