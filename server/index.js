// Minimal WebSocket relay server. Pair two clients (HCE and READER) by session id.
const http = require('http');
const WebSocket = require('ws');
const url = require('url');

const server = http.createServer();
const wss = new WebSocket.Server({ server });

/** sessions: sessionId -> { HCE: ws|null, READER: ws|null } */
const sessions = new Map();

function getSession(sessionId) {
  if (!sessions.has(sessionId)) {
    sessions.set(sessionId, { HCE: null, READER: null });
  }
  return sessions.get(sessionId);
}

wss.on('connection', (ws, req) => {
  const { query } = url.parse(req.url, true);
  const sessionId = (query.session || 'default').toString();
  const role = (query.role || 'HCE').toString().toUpperCase();
  if (!['HCE', 'READER'].includes(role)) {
    ws.close(1008, 'Invalid role');
    return;
  }
  const sess = getSession(sessionId);
  if (sess[role]) {
    ws.close(1008, 'Role already connected');
    return;
  }
  sess[role] = ws;
  console.log(`Connected: session=${sessionId} role=${role}`);

  ws.on('message', (msg) => {
    const peerRole = role === 'HCE' ? 'READER' : 'HCE';
    const peer = sess[peerRole];
    if (peer && peer.readyState === WebSocket.OPEN) {
      peer.send(msg);
    }
  });

  ws.on('close', () => {
    console.log(`Closed: session=${sessionId} role=${role}`);
    if (sess[role] === ws) sess[role] = null;
  });

  ws.on('error', (err) => {
    console.error(`WS error: ${err.message}`);
  });
});

const PORT = process.env.PORT || 8080;
server.listen(PORT, () => {
  console.log(`Relay server listening on ws://0.0.0.0:${PORT}`);
});
