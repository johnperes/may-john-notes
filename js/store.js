import { firebaseConfig, isFirebaseConfigured } from './firebase-config.js';
import { computeLastChange } from './changes.js';

export const DEFAULT_CATEGORIES = [
  { id: 'casamento', name: 'Casamento', emoji: '💍', isDefault: true },
  { id: 'compras', name: 'Compras', emoji: '🛒', isDefault: true },
  { id: 'tarefas', name: 'Tarefas', emoji: '✅', isDefault: true },
  { id: 'ideias', name: 'Ideias', emoji: '💡', isDefault: true }
];

const LOCAL_NOTES_KEY = 'mj_local_notes_v1';
const LOCAL_CATS_KEY = 'mj_local_cats_v1';
const PERSONA_STORAGE_KEY = 'mj_persona_v1';

const FIREBASE_VERSION = '11.4.0';

export class NotesStore {
  constructor() {
    this.mode = isFirebaseConfigured() ? 'firebase' : 'unconfigured';
    this.auth = null;
    this.db = null;
    this.fb = null;
    this.user = null;
    this.unsubNotes = null;
    this.unsubCats = null;
    this.app = null;
    this.baseline = new Map();

    this.onPersonaChange = null;
    this.onAuthChange = null;
    this.onNotesChange = null;
    this.onCategoriesChange = null;
    this.onSyncStatus = null;
  }

  async init() {
    window.addEventListener('online', () => this._emitNetworkStatus());
    window.addEventListener('offline', () => this._emitNetworkStatus());

    if (this.mode === 'unconfigured') {
      if (this.onAuthChange) this.onAuthChange(null, 'unconfigured');
      return;
    }

    try {
      const [appMod, authMod, fsMod] = await Promise.all([
        import(`https://www.gstatic.com/firebasejs/${FIREBASE_VERSION}/firebase-app.js`),
        import(`https://www.gstatic.com/firebasejs/${FIREBASE_VERSION}/firebase-auth.js`),
        import(`https://www.gstatic.com/firebasejs/${FIREBASE_VERSION}/firebase-firestore.js`)
      ]);

      this.fb = { ...appMod, ...authMod, ...fsMod };
      const app = appMod.initializeApp(firebaseConfig);
      this.app = app;
      this.auth = authMod.initializeAuth(app, {
        persistence: [
          authMod.indexedDBLocalPersistence,
          authMod.browserLocalPersistence
        ],
        popupRedirectResolver: authMod.browserPopupRedirectResolver
      });

      // Cache offline persistente em IndexedDB (sincroniza múltiplas abas e funciona sem internet)
      this.db = fsMod.initializeFirestore(app, {
        localCache: fsMod.persistentLocalCache({
          tabManager: fsMod.persistentMultipleTabManager()
        })
      });

      // Captura eventual retorno de login via redirect em navegadores mobile
      authMod.getRedirectResult(this.auth).catch((err) => {
        console.warn('Erro no retorno de redirect Auth:', err);
      });

      authMod.onAuthStateChanged(this.auth, async (user) => {
        if (!user) {
          this._stopSubscriptions();
          this.user = null;
          if (this.onAuthChange) this.onAuthChange(null, 'signed_out');
          return;
        }

        // Verifica permissão diretamente nas Rules privadas do Firestore
        // e já recupera se este UID é May ou John (sem nenhum e-mail exposto no código!)
        try {
          const profileRef = fsMod.doc(this.db, 'profiles', user.uid);
          const profileSnap = await fsMod.getDoc(profileRef);
          if (profileSnap.exists()) {
            const savedPersona = profileSnap.data()?.persona;
            if (savedPersona === 'May' || savedPersona === 'John') {
              localStorage.setItem(PERSONA_STORAGE_KEY, savedPersona);
            }
          }
        } catch (err) {
          if (err?.code === 'permission-denied') {
            await this._handleUnauthorizedAccount(user.email);
            return;
          }
          // Se estiver offline, segue com o cache local normalmente
          console.warn('Leitura de perfil offline ou pendente:', err);
        }

        this.user = user;
        this._startSubscriptions();
        if (this.onAuthChange) this.onAuthChange(user, 'signed_in');
      });
    } catch (err) {
      console.error('Erro ao inicializar Firebase:', err);
      if (this.onAuthChange) {
        this.onAuthChange(null, 'error', 'Não foi possível conectar ao Firebase. Verifique o js/firebase-config.js.');
      }
    }
  }

  async _handleUnauthorizedAccount(email) {
    this._stopSubscriptions();
    this.user = null;
    if (this.auth && this.fb) {
      await this.fb.signOut(this.auth);
    }
    if (this.onAuthChange) {
      this.onAuthChange(
        null,
        'unauthorized',
        `A conta ${email || 'selecionada'} não tem permissão nas regras do Firebase. Apenas May e John podem acessar.`
      );
    }
  }

  getPersona() {
    return localStorage.getItem(PERSONA_STORAGE_KEY) || '';
  }

  setPersona(persona) {
    if (persona !== 'May' && persona !== 'John') return;
    localStorage.setItem(PERSONA_STORAGE_KEY, persona);
    if (this.onPersonaChange) this.onPersonaChange(persona);

    // Salva a escolha vinculada ao UID no Firestore para lembrar em outros aparelhos
    if (this.mode === 'firebase' && this.db && this.fb && this.user?.uid) {
      const { doc, setDoc } = this.fb;
      setDoc(
        doc(this.db, 'profiles', this.user.uid),
        { persona, updatedAt: Date.now() },
        { merge: true }
      ).catch((err) => console.warn('Não foi possível salvar perfil na nuvem:', err));
    }
  }

  startLocalDemoMode() {
    this.mode = 'local';
    this.user = { uid: 'local-demo', email: 'Modo Local (apenas neste aparelho)' };

    if (!localStorage.getItem(LOCAL_NOTES_KEY)) {
      const now = Date.now();
      const seedNotes = [
        {
          id: 'demo-1',
          type: 'checklist',
          title: 'Lista de Compras da Semana',
          content: 'Lembrar de olhar a validade dos laticínios',
          category: 'compras',
          color: 'sage',
          pinned: true,
          items: [
            { id: 'i1', text: 'Café especial em grãos', done: true, checkedBy: 'John' },
            { id: 'i2', text: 'Frutas (morango, banana e uva)', done: false, checkedBy: null },
            { id: 'i3', text: 'Azeite extra virgem', done: false, checkedBy: null }
          ],
          createdBy: 'May',
          updatedBy: 'John',
          createdAt: now - 3600000,
          updatedAt: now - 600000
        },
        {
          id: 'demo-2',
          type: 'note',
          title: 'Ideias para a Lua de Mel ✨',
          content: '• Pesquisar pousadas aconchegantes na serra\n• Separar documentos e reservas com 3 meses de antecedência\n• Montar playlist da viagem juntos!',
          category: 'casamento',
          color: 'rose',
          pinned: false,
          items: [],
          createdBy: 'May',
          updatedBy: 'May',
          createdAt: now - 7200000,
          updatedAt: now - 3600000
        }
      ];
      localStorage.setItem(LOCAL_NOTES_KEY, JSON.stringify(seedNotes));
    }

    this._emitLocalData();
    if (this.onSyncStatus) this.onSyncStatus('local', 'Modo Local');
    if (this.onAuthChange) this.onAuthChange(this.user, 'signed_in');
  }

  async signInWithGoogle() {
    if (!this.auth || !this.fb) return;
    const provider = new this.fb.GoogleAuthProvider();
    provider.setCustomParameters({ prompt: 'select_account' });
    try {
      await this.fb.signInWithPopup(this.auth, provider);
    } catch (err) {
      // Fallback para redirect em navegadores mobile que bloqueiam popups em PWA
      if (err.code === 'auth/popup-blocked') {
        await this.fb.signInWithRedirect(this.auth, provider);
        return;
      }
      throw err;
    }
  }

  async signOut() {
    if (this.mode === 'local') {
      this.mode = isFirebaseConfigured() ? 'firebase' : 'unconfigured';
      this.user = null;
      if (this.onAuthChange) this.onAuthChange(null, this.mode === 'unconfigured' ? 'unconfigured' : 'signed_out');
      return;
    }
    if (this.auth && this.fb) {
      await this.fb.signOut(this.auth);
    }
  }

  _startSubscriptions() {
    this._stopSubscriptions();
    const { collection, query, orderBy, onSnapshot } = this.fb;

    const notesQuery = query(collection(this.db, 'notes'), orderBy('updatedAt', 'desc'));
    this.unsubNotes = onSnapshot(
      notesQuery,
      { includeMetadataChanges: true },
      (snapshot) => {
        const notes = snapshot.docs.map((d) => ({ id: d.id, ...d.data() }));
        notes.forEach((n) => this.baseline.set(n.id, n));
        if (this.onNotesChange) this.onNotesChange(notes, { fromCache: snapshot.metadata.fromCache });

        if (!navigator.onLine) {
          if (this.onSyncStatus) this.onSyncStatus('offline', 'Offline (salvo no celular)');
        } else if (snapshot.metadata.hasPendingWrites) {
          if (this.onSyncStatus) this.onSyncStatus('syncing', 'Sincronizando...');
        } else {
          if (this.onSyncStatus) this.onSyncStatus('synced', 'Sincronizado');
        }
      },
      async (err) => {
        console.error('Erro no listener de notas:', err);
        if (err?.code === 'permission-denied') {
          await this._handleUnauthorizedAccount(this.user?.email);
          return;
        }
        if (this.onSyncStatus) this.onSyncStatus('offline', 'Offline');
      }
    );

    const catsQuery = query(collection(this.db, 'categories'), orderBy('createdAt', 'asc'));
    this.unsubCats = onSnapshot(
      catsQuery,
      (snapshot) => {
        const customCats = snapshot.docs.map((d) => ({ id: d.id, ...d.data(), isDefault: false }));
        if (this.onCategoriesChange) {
          this.onCategoriesChange([...DEFAULT_CATEGORIES, ...customCats]);
        }
      },
      (err) => {
        if (err?.code !== 'permission-denied') {
          console.warn('Erro no listener de categorias:', err);
        }
      }
    );
  }

  _stopSubscriptions() {
    if (this.unsubNotes) {
      this.unsubNotes();
      this.unsubNotes = null;
    }
    if (this.unsubCats) {
      this.unsubCats();
      this.unsubCats = null;
    }
  }

  _emitNetworkStatus() {
    if (this.mode === 'local') {
      if (this.onSyncStatus) this.onSyncStatus('local', 'Modo Local');
      return;
    }
    if (!navigator.onLine) {
      if (this.onSyncStatus) this.onSyncStatus('offline', 'Offline (salvo no celular)');
    } else {
      if (this.onSyncStatus) this.onSyncStatus('synced', 'Sincronizado');
    }
  }

  _emitLocalData() {
    const notes = JSON.parse(localStorage.getItem(LOCAL_NOTES_KEY) || '[]');
    notes.sort((a, b) => (b.updatedAt || 0) - (a.updatedAt || 0));
    const customCats = JSON.parse(localStorage.getItem(LOCAL_CATS_KEY) || '[]');
    notes.forEach((n) => this.baseline.set(n.id, n));
    if (this.onNotesChange) this.onNotesChange(notes, { fromCache: false, local: true });
    if (this.onCategoriesChange) this.onCategoriesChange([...DEFAULT_CATEGORIES, ...customCats]);
  }

  async saveNote(noteData) {
    const persona = this.getPersona() || 'May';
    const now = Date.now();
    const id = noteData.id || `note_${now}_${Math.random().toString(36).slice(2, 8)}`;

    const payload = {
      type: noteData.type || 'note',
      title: (noteData.title || '').trim(),
      content: noteData.content || '',
      contentHtml: noteData.contentHtml || '',
      category: noteData.category || 'ideias',
      color: noteData.color || 'default',
      pinned: Boolean(noteData.pinned),
      notify: Boolean(noteData.notify),
      items: Array.isArray(noteData.items) ? noteData.items : [],
      createdBy: noteData.createdBy || persona,
      createdAt: noteData.createdAt || now,
      updatedBy: persona,
      updatedAt: now
    };

    payload.lastChange = computeLastChange(this.baseline.get(id), payload, persona, now);

    if (this.mode === 'local') {
      const notes = JSON.parse(localStorage.getItem(LOCAL_NOTES_KEY) || '[]');
      const idx = notes.findIndex((n) => n.id === id);
      const record = { id, ...payload };
      if (idx >= 0) notes[idx] = record;
      else notes.unshift(record);
      localStorage.setItem(LOCAL_NOTES_KEY, JSON.stringify(notes));
      this._emitLocalData();
      return record;
    }

    const { doc, setDoc } = this.fb;
    await setDoc(doc(this.db, 'notes', id), payload, { merge: true });
    this.baseline.set(id, { id, ...payload });
    return { id, ...payload };
  }

  // Liga/desliga o sininho sem alterar updatedAt/updatedBy (não dispara aviso de edição)
  async setNotify(noteId, value) {
    if (!noteId) return;
    if (this.mode === 'local') {
      const notes = JSON.parse(localStorage.getItem(LOCAL_NOTES_KEY) || '[]');
      const idx = notes.findIndex((n) => n.id === noteId);
      if (idx >= 0) {
        notes[idx].notify = Boolean(value);
        localStorage.setItem(LOCAL_NOTES_KEY, JSON.stringify(notes));
        this._emitLocalData();
      }
      return;
    }
    const { doc, updateDoc } = this.fb;
    await updateDoc(doc(this.db, 'notes', noteId), { notify: Boolean(value) });
  }

  async toggleChecklistItem(note, itemId, checked) {
    const persona = this.getPersona() || 'May';
    const updatedItems = (note.items || []).map((item) =>
      item.id === itemId
        ? { ...item, done: checked, checkedBy: checked ? persona : null }
        : item
    );
    return this.saveNote({
      ...note,
      items: updatedItems
    });
  }

  async deleteNote(noteId) {
    if (!noteId) return;
    if (this.mode === 'local') {
      const notes = JSON.parse(localStorage.getItem(LOCAL_NOTES_KEY) || '[]').filter(
        (n) => n.id !== noteId
      );
      localStorage.setItem(LOCAL_NOTES_KEY, JSON.stringify(notes));
      this._emitLocalData();
      return;
    }
    const { doc, deleteDoc } = this.fb;
    await deleteDoc(doc(this.db, 'notes', noteId));
  }

  async addCategory(name, emoji = '📁') {
    const cleanName = name.trim();
    if (!cleanName) return;
    const slug = cleanName
      .toLowerCase()
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .replace(/[^a-z0-9]+/g, '-')
      .replace(/(^-|-$)/g, '');
    const id = `${slug || 'pasta'}-${Date.now().toString(36).slice(-4)}`;
    const cat = {
      name: cleanName,
      emoji: (emoji || '📁').trim() || '📁',
      createdAt: Date.now(),
      createdBy: this.getPersona() || 'May'
    };

    if (this.mode === 'local') {
      const customCats = JSON.parse(localStorage.getItem(LOCAL_CATS_KEY) || '[]');
      customCats.push({ id, ...cat, isDefault: false });
      localStorage.setItem(LOCAL_CATS_KEY, JSON.stringify(customCats));
      this._emitLocalData();
      return id;
    }

    const { doc, setDoc } = this.fb;
    await setDoc(doc(this.db, 'categories', id), cat);
    return id;
  }

  async deleteCategory(catId) {
    if (this.mode === 'local') {
      const customCats = JSON.parse(localStorage.getItem(LOCAL_CATS_KEY) || '[]').filter(
        (c) => c.id !== catId
      );
      localStorage.setItem(LOCAL_CATS_KEY, JSON.stringify(customCats));
      this._emitLocalData();
      return;
    }
    const { doc, deleteDoc } = this.fb;
    await deleteDoc(doc(this.db, 'categories', catId));
  }
}
