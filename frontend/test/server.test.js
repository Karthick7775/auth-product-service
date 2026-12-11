import assert from 'node:assert/strict';
import http from 'node:http';
import { after, before, describe, it } from 'node:test';
import { createApp } from '../src/createApp.js';

function listen(server) {
  return new Promise((resolve) => server.listen(0, '127.0.0.1', () => resolve(server.address().port)));
}

function close(server) {
  return new Promise((resolve) => server.close(resolve));
}

/** Stand-in for the Spring Boot API: echoes what the proxy forwarded. */
function startStubBackend() {
  return http.createServer((req, res) => {
    let body = '';
    req.on('data', (chunk) => { body += chunk; });
    req.on('end', () => {
      res.writeHead(req.url === '/api/missing' ? 404 : 200, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({
        method: req.method,
        url: req.url,
        authorization: req.headers.authorization ?? null,
        forwardedFor: req.headers['x-forwarded-for'] ?? null,
        body,
      }));
    });
  });
}

describe('Express frontend server', () => {
  let backend;
  let ui;
  let uiPort;
  let deadUi;
  let deadUiPort;

  before(async () => {
    backend = startStubBackend();
    const backendPort = await listen(backend);
    ui = http.createServer(createApp({ backendUrl: `http://127.0.0.1:${backendPort}` }));
    uiPort = await listen(ui);
    // second instance pointing at a port where nothing is listening
    deadUi = http.createServer(createApp({ backendUrl: 'http://127.0.0.1:1' }));
    deadUiPort = await listen(deadUi);
  });

  after(async () => {
    await Promise.all([close(backend), close(ui), close(deadUi)]);
  });

  it('serves the single-page app at /', async () => {
    const res = await fetch(`http://127.0.0.1:${uiPort}/`);
    assert.equal(res.status, 200);
    assert.match(res.headers.get('content-type'), /text\/html/);
    assert.match(await res.text(), /id="app"/);
  });

  it('serves the script and stylesheet', async () => {
    for (const file of ['app.js', 'styles.css']) {
      const res = await fetch(`http://127.0.0.1:${uiPort}/${file}`);
      assert.equal(res.status, 200, file);
    }
  });

  it('sends security headers and hides x-powered-by', async () => {
    const res = await fetch(`http://127.0.0.1:${uiPort}/`);
    assert.ok(res.headers.get('content-security-policy'));
    assert.equal(res.headers.get('x-content-type-options'), 'nosniff');
    assert.equal(res.headers.get('x-powered-by'), null);
  });

  it('proxies GET /api requests with query string and Authorization header', async () => {
    const res = await fetch(`http://127.0.0.1:${uiPort}/api/products?page=1&size=5`, {
      headers: { Authorization: 'Bearer abc.def.ghi' },
    });
    const data = await res.json();
    assert.equal(res.status, 200);
    assert.equal(data.method, 'GET');
    assert.equal(data.url, '/api/products?page=1&size=5');
    assert.equal(data.authorization, 'Bearer abc.def.ghi');
    assert.ok(data.forwardedFor, 'X-Forwarded-For should be set');
  });

  it('proxies POST bodies untouched', async () => {
    const payload = JSON.stringify({ username: 'john_smith', password: 'Passw0rd!' });
    const res = await fetch(`http://127.0.0.1:${uiPort}/api/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: payload,
    });
    const data = await res.json();
    assert.equal(data.method, 'POST');
    assert.equal(data.body, payload);
  });

  it('passes backend error statuses through', async () => {
    const res = await fetch(`http://127.0.0.1:${uiPort}/api/missing`);
    assert.equal(res.status, 404);
  });

  it('answers 502 with a JSON message when the backend is down', async () => {
    const res = await fetch(`http://127.0.0.1:${deadUiPort}/api/dashboard`);
    const data = await res.json();
    assert.equal(res.status, 502);
    assert.equal(data.status, 502);
    assert.match(data.message, /not reachable/);
  });

  it('does not proxy non-API paths', async () => {
    const res = await fetch(`http://127.0.0.1:${uiPort}/swagger-ui.html`);
    assert.equal(res.status, 404);
  });
});
