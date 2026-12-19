// Modelo do firebase-config.js — os valores ${...} são preenchidos no deploy
// pelo GitHub Actions a partir dos GitHub Secrets (ver .github/workflows/deploy.yml).
// Para rodar localmente, copie este arquivo para js/firebase-config.js e preencha
// com suas chaves (o js/firebase-config.js real está no .gitignore).

export const firebaseConfig = {
  apiKey: "${FIREBASE_API_KEY}",
  authDomain: "${FIREBASE_AUTH_DOMAIN}",
  projectId: "${FIREBASE_PROJECT_ID}",
  storageBucket: "${FIREBASE_STORAGE_BUCKET}",
  messagingSenderId: "${FIREBASE_MESSAGING_SENDER_ID}",
  appId: "${FIREBASE_APP_ID}"
};

// Chave pública VAPID para push (vem do secret FIREBASE_VAPID_KEY; vazio desativa o push)
export const vapidKey = "${FIREBASE_VAPID_KEY}";

export function isFirebaseConfigured() {
  return Boolean(
    firebaseConfig.apiKey &&
      !firebaseConfig.apiKey.includes("COLE_SUA_API_KEY") &&
      firebaseConfig.projectId &&
      !firebaseConfig.projectId.includes("SEU_PROJETO")
  );
}
