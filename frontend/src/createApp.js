import path from 'node:path';
import { fileURLToPath } from 'node:url';
import express from 'express';
import helmet from 'helmet';
import { createProxyMiddleware } from 'http-proxy-middleware';

const publicDir = path.join(path.dirname(fileURLToPath(import.meta.url)), '..', 'public');

/**
 * Builds the Express app: static UI + a reverse proxy that forwards /api/* to the Spring Boot
 * backend. Serving both from one origin means the browser never makes a cross-origin request,
 * so the backend needs no CORS configuration.
 */
export function createApp({ backendUrl }) {
  const app = express();
  app.disable('x-powered-by');

  // Strict CSP: the UI uses only same-origin scripts and styles (no inline code).
  const directives = helmet.contentSecurityPolicy.getDefaultDirectives();
  delete directives['upgrade-insecure-requests']; // would break plain-http local use in some browsers
  app.use(helmet({ contentSecurityPolicy: { directives } }));

  app.get('/healthz', (_req, res) => res.json({ status: 'ok' }));

  // The proxy must come before any body parser so request bodies stream through untouched.
  app.use(
    createProxyMiddleware({
      target: backendUrl,
      pathFilter: '/api',
      changeOrigin: true,
      xfwd: true, // adds X-Forwarded-For so the backend can see the real client when it trusts the header
      on: {
        error: (err, _req, res) => {
          console.error(`[proxy] ${err.message}`);
          if (typeof res.writeHead !== 'function') {
            res.destroy?.(); // a raw socket, not an HTTP response
            return;
          }
          if (!res.headersSent) {
            res.writeHead(502, { 'Content-Type': 'application/json' });
          }
          res.end(JSON.stringify({
            status: 502,
            error: 'Bad Gateway',
            message: `The API server at ${backendUrl} is not reachable. Start the Spring Boot backend and try again.`,
          }));
        },
      },
    }),
  );

  app.use(express.static(publicDir, { index: 'index.html' }));
  return app;
}
