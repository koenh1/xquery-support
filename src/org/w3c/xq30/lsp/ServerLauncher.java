package org.w3c.xq30.lsp;

import org.eclipse.lsp4j.jsonrpc.Launcher;
import org.eclipse.lsp4j.launch.LSPLauncher;
import org.eclipse.lsp4j.services.LanguageClient;

/**
 * Entry point for the LSP language server.
 * Communicates over stdin/stdout using JSON-RPC.
 */
public class ServerLauncher {

    public static void main(String[] args) throws Exception {
        XQueryLanguageServer server = new XQueryLanguageServer();

        Launcher<LanguageClient> launcher = LSPLauncher.createServerLauncher(
            server, System.in, System.out
        );

        LanguageClient client = launcher.getRemoteProxy();
        server.connect(client);

        launcher.startListening().get();
    }
}
