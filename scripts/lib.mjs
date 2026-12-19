// Lógica pura do job de notificações (testável sem Firebase).

const INVALID_TOKEN_CODES = [
  'messaging/registration-token-not-registered',
  'messaging/invalid-registration-token'
];

export function isInvalidTokenError(code) {
  return INVALID_TOKEN_CODES.includes(code);
}

// notes: [{id, ...data}], tokens: [{token, persona}], sent: {noteId: changeId}
// Retorna a lista de envios a fazer (só a ÚLTIMA mudança de cada nota,
// só para tokens de OUTRA pessoa) e os ids que não precisam mais de envio.
export function planNotifications({ notes, tokens, sent }) {
  const sends = [];
  const skip = {};

  for (const n of notes) {
    const lc = n.lastChange;
    if (!n.notify || !lc || !lc.id || !lc.by) continue;
    if (sent[n.id] === lc.id) continue;

    const targets = tokens.filter((t) => t.persona !== lc.by);
    if (!targets.length) {
      skip[n.id] = lc.id;
      continue;
    }

    sends.push({
      noteId: n.id,
      changeId: lc.id,
      body: lc.text,
      tokens: targets.map((t) => t.token)
    });
  }

  return { sends, skip };
}

export function buildMessage(token, send) {
  return {
    token,
    data: { title: 'May & John', body: send.body, noteId: send.noteId },
    webpush: { headers: { Urgency: 'high', TTL: '86400' } }
  };
}
