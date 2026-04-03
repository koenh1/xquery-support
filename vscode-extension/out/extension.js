"use strict";
var __createBinding = (this && this.__createBinding) || (Object.create ? (function(o, m, k, k2) {
    if (k2 === undefined) k2 = k;
    var desc = Object.getOwnPropertyDescriptor(m, k);
    if (!desc || ("get" in desc ? !m.__esModule : desc.writable || desc.configurable)) {
      desc = { enumerable: true, get: function() { return m[k]; } };
    }
    Object.defineProperty(o, k2, desc);
}) : (function(o, m, k, k2) {
    if (k2 === undefined) k2 = k;
    o[k2] = m[k];
}));
var __setModuleDefault = (this && this.__setModuleDefault) || (Object.create ? (function(o, v) {
    Object.defineProperty(o, "default", { enumerable: true, value: v });
}) : function(o, v) {
    o["default"] = v;
});
var __importStar = (this && this.__importStar) || (function () {
    var ownKeys = function(o) {
        ownKeys = Object.getOwnPropertyNames || function (o) {
            var ar = [];
            for (var k in o) if (Object.prototype.hasOwnProperty.call(o, k)) ar[ar.length] = k;
            return ar;
        };
        return ownKeys(o);
    };
    return function (mod) {
        if (mod && mod.__esModule) return mod;
        var result = {};
        if (mod != null) for (var k = ownKeys(mod), i = 0; i < k.length; i++) if (k[i] !== "default") __createBinding(result, mod, k[i]);
        __setModuleDefault(result, mod);
        return result;
    };
})();
Object.defineProperty(exports, "__esModule", { value: true });
exports.activate = activate;
exports.deactivate = deactivate;
const path = __importStar(require("path"));
const vscode = __importStar(require("vscode"));
const node_1 = require("vscode-languageclient/node");
let client;
function activate(context) {
    const config = vscode.workspace.getConfiguration('xqueryFormatter');
    const javaPath = config.get('javaPath') || 'java';
    // Resolve the JAR path
    let jarPath = config.get('serverJar') || '';
    if (!jarPath) {
        // Default: look for the jar relative to the extension
        jarPath = path.join(context.extensionPath, '..', 'build', 'libs', 'xquery-support-all.jar');
    }
    const serverOptions = {
        command: javaPath,
        args: ['-jar', jarPath, '--lsp'],
    };
    const clientOptions = {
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
    client = new node_1.LanguageClient('xqueryXsltFormatter', 'XQuery/XSLT Language Server', serverOptions, clientOptions);
    client.start();
    context.subscriptions.push({
        dispose: () => {
            if (client) {
                client.stop();
            }
        },
    });
}
function deactivate() {
    if (client) {
        return client.stop();
    }
    return undefined;
}
//# sourceMappingURL=extension.js.map