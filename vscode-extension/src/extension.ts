import * as path from 'path';
import * as vscode from 'vscode';
import {
  LanguageClient,
  LanguageClientOptions,
  ServerOptions,
} from 'vscode-languageclient/node';

let client: LanguageClient | undefined;

export function activate(context: vscode.ExtensionContext) {
  const config = vscode.workspace.getConfiguration('xqueryFormatter');
  const javaPath = config.get<string>('javaPath') || 'java';

  // Resolve the JAR path
  let jarPath = config.get<string>('serverJar') || '';
  if (!jarPath) {
    // Default: look for the jar relative to the extension
    jarPath = path.join(context.extensionPath, '..', 'build', 'libs', 'xquery-support-all.jar');
  }

  const serverOptions: ServerOptions = {
    command: javaPath,
    args: ['-jar', jarPath, '--lsp'],
  };

  const clientOptions: LanguageClientOptions = {
    documentSelector: [
      { scheme: 'file', language: 'xquery' },
      { scheme: 'file', language: 'xsl' },
      { scheme: 'file', pattern: '**/*.xq' },
      { scheme: 'file', pattern: '**/*.xquery' },
      { scheme: 'file', pattern: '**/*.xqm' },
      { scheme: 'file', pattern: '**/*.xql' },
      { scheme: 'file', pattern: '**/*.xqy' },
      { scheme: 'file', pattern: '**/*.xsl' },
      { scheme: 'file', pattern: '**/*.xslt' },
    ],
  };

  client = new LanguageClient(
    'xqueryXsltFormatter',
    'XQuery/XSLT Language Server',
    serverOptions,
    clientOptions
  );

  client.start();
  context.subscriptions.push({
    dispose: () => {
      if (client) {
        client.stop();
      }
    },
  });
}

export function deactivate(): Thenable<void> | undefined {
  if (client) {
    return client.stop();
  }
  return undefined;
}
