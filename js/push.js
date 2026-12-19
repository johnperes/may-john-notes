// Push (FCM) no navegador: registra o token deste aparelho no Firestore
// para o job agendado (GitHub Actions) enviar notificações com o app fechado.
import { vapidKey } from './firebase-config.js';

const FIREBASE_VERSION = '11.4.0';
const TOKEN_KEY = 'mj_fcm_token';

export function isPushConfigured() {
  return Boolean(vapidKey && !vapidKey.includes('${'));
}

async function getMessagingModule() {
  const mod = await import(
    `https://www.gstatic.com/firebasejs/${FIREBASE_VERSION}/firebase-messaging.js`
  );
  if (!(await mod.isSupported())) return null;
  return mod;
}

// Pede/renova o token e salva em fcmTokens/{token} com a persona atual.
export async function enablePush(store) {
  if (store.mode !== 'firebase' || !store.db || !store.fb || !store.user) {
    return { ok: false, reason: 'sem-login' };
  }
  if (!isPushConfigured()) return { ok: false, reason: 'sem-vapid' };
  if (!('serviceWorker' in navigator) || !('Notification' in window)) {
    return { ok: false, reason: 'sem-suporte' };
  }
  if (Notification.permission !== 'granted') return { ok: false, reason: 'sem-permissao' };

  try {
    const mod = await getMessagingModule();
    if (!mod) return { ok: false, reason: 'sem-suporte' };

    const registration = await navigator.serviceWorker.ready;
    const messaging = mod.getMessaging(store.app);
    const token = await mod.getToken(messaging, {
      vapidKey,
      serviceWorkerRegistration: registration
    });
    if (!token) return { ok: false, reason: 'sem-token' };

    const { doc, setDoc } = store.fb;
    await setDoc(
      doc(store.db, 'fcmTokens', token),
      {
        persona: store.getPersona() || '',
        uid: store.user.uid,
        platform: (navigator.userAgent || '').slice(0, 120),
        updatedAt: Date.now()
      },
      { merge: true }
    );
    localStorage.setItem(TOKEN_KEY, token);
    return { ok: true, token };
  } catch (err) {
    console.warn('Falha ao ativar push:', err);
    return { ok: false, reason: 'erro', error: err };
  }
}

// Remove o token deste aparelho (usar antes de sair da conta).
export async function disablePush(store) {
  const token = localStorage.getItem(TOKEN_KEY);
  if (!token) return;
  try {
    if (store.db && store.fb) {
      const { doc, deleteDoc } = store.fb;
      await deleteDoc(doc(store.db, 'fcmTokens', token));
    }
  } catch (err) {
    console.warn('Falha ao remover token push:', err);
  }
  localStorage.removeItem(TOKEN_KEY);
}
