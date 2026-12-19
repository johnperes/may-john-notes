// Job agendado (GitHub Actions): envia push FCM para mudanças em notas com sininho ligado.
import admin from 'firebase-admin';
import { planNotifications, buildMessage, isInvalidTokenError } from './lib.mjs';

const raw = process.env.FIREBASE_SERVICE_ACCOUNT;
if (!raw) {
  console.error('Secret FIREBASE_SERVICE_ACCOUNT não configurado.');
  process.exit(1);
}

admin.initializeApp({ credential: admin.credential.cert(JSON.parse(raw)) });
const db = admin.firestore();
const messaging = admin.messaging();

const runStart = Date.now();
const metaRef = db.doc('meta/notifier');
const meta = (await metaRef.get()).data() || {};
const sent = meta.sent || {};

// Janela com sobreposição (relógios dos aparelhos podem divergir); o dedupe é por lastChange.id
const since = (meta.lastRun || runStart - 15 * 60 * 1000) - 10 * 60 * 1000;

const notesSnap = await db.collection('notes').where('updatedAt', '>', since).get();
const notes = notesSnap.docs.map((d) => ({ id: d.id, ...d.data() }));

const tokensSnap = await db.collection('fcmTokens').get();
const tokens = tokensSnap.docs.map((d) => ({ token: d.id, persona: d.data().persona || '' }));

const { sends, skip } = planNotifications({ notes, tokens, sent });
console.log(`Notas na janela: ${notes.length} | tokens: ${tokens.length} | envios: ${sends.length}`);

for (const send of sends) {
  const messages = send.tokens.map((t) => buildMessage(t, send));
  const res = await messaging.sendEach(messages);

  await Promise.all(
    res.responses.map(async (r, i) => {
      if (!r.success && isInvalidTokenError(r.error?.code)) {
        await db.doc(`fcmTokens/${send.tokens[i]}`).delete();
        console.log('Token inválido removido.');
      } else if (!r.success) {
        console.warn('Falha ao enviar:', r.error?.code);
      }
    })
  );

  sent[send.noteId] = send.changeId;
  console.log(`Push enviado para "${send.noteId}": ${res.successCount}/${messages.length}`);
}

Object.assign(sent, skip);

// Mantém só as últimas 300 entradas
const trimmed = Object.fromEntries(Object.entries(sent).slice(-300));
await metaRef.set({ lastRun: runStart, sent: trimmed });
console.log('Concluído.');
