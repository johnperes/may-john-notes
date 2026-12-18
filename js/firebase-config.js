// ============================================================================
// CONFIGURAÇÃO DO FIREBASE — MAY & JOHN NOTES
// ============================================================================
// Privacidade & Segurança:
// 1. Nenhum e-mail pessoal fica neste arquivo ou no GitHub!
// 2. Os 2 e-mails autorizados ficam SOMENTE lá no painel privado do Firebase
//    (em Firestore Database -> aba Rules).
// 3. As chaves abaixo identificam apenas o projeto Firebase para o navegador;
//    qualquer conta Google fora das suas Rules é bloqueada pelo servidor.
// ============================================================================

export const firebaseConfig = {
  apiKey: "AIzaSyBl0jXjyIdJp3mhSvGKubmUVUhAnN2cNPo",
  authDomain: "may-john-notes.firebaseapp.com",
  projectId: "may-john-notes",
  storageBucket: "may-john-notes.firebasestorage.app",
  messagingSenderId: "303213267743",
  appId: "1:303213267743:web:bd1615776d10e4d5197e2a"
};

export function isFirebaseConfigured() {
  return Boolean(
    firebaseConfig.apiKey &&
      !firebaseConfig.apiKey.includes("COLE_SUA_API_KEY") &&
      firebaseConfig.projectId &&
      !firebaseConfig.projectId.includes("SEU_PROJETO")
  );
}
