import { NotesStore, DEFAULT_CATEGORIES } from './store.js';

const store = new NotesStore();

// Estado da UI
let allNotes = [];
let categories = [...DEFAULT_CATEGORIES];
let activeCategory = 'all';
let searchQuery = '';
let deferredInstallPrompt = null;
let notesInitialized = false;

// Estado do Editor
let draft = null;
let draftDirty = false;
let autosaveTimer = null;

// Elementos DOM
const el = {
  authScreen: document.getElementById('auth-screen'),
  authError: document.getElementById('auth-error'),
  fbConfiguredActions: document.getElementById('firebase-configured-actions'),
  fbUnconfiguredBox: document.getElementById('firebase-unconfigured-box'),
  btnGoogleLogin: document.getElementById('btn-google-login'),
  btnDemoMode: document.getElementById('btn-demo-mode'),
  btnOpenSetupHelp: document.getElementById('btn-open-setup-help'),
  setupHelpModal: document.getElementById('setup-help-modal'),
  btnCloseSetupHelp: document.getElementById('btn-close-setup-help'),

  profileModal: document.getElementById('profile-modal'),
  appShell: document.getElementById('app-shell'),
  syncBadge: document.getElementById('sync-badge'),
  syncText: document.getElementById('sync-text'),
  btnInstallPwa: document.getElementById('btn-install-pwa'),
  btnThemeToggle: document.getElementById('btn-theme-toggle'),
  iconMoon: document.getElementById('icon-moon'),
  iconSun: document.getElementById('icon-sun'),
  btnUserMenu: document.getElementById('btn-user-menu'),
  currentUserAvatar: document.getElementById('current-user-avatar'),
  currentUserName: document.getElementById('current-user-name'),

  searchInput: document.getElementById('search-input'),
  btnClearSearch: document.getElementById('btn-clear-search'),
  categoriesList: document.getElementById('categories-list'),
  btnManageCategories: document.getElementById('btn-manage-categories'),

  iosInstallTip: document.getElementById('ios-install-tip'),
  btnCloseIosTip: document.getElementById('btn-close-ios-tip'),
  pinnedSection: document.getElementById('pinned-section'),
  pinnedGrid: document.getElementById('pinned-grid'),
  othersSection: document.getElementById('others-section'),
  othersLabel: document.getElementById('others-label'),
  notesGrid: document.getElementById('notes-grid'),
  emptyState: document.getElementById('empty-state'),
  emptyTitle: document.getElementById('empty-title'),
  emptySubtitle: document.getElementById('empty-subtitle'),

  btnNewNote: document.getElementById('btn-new-note'),
  btnNewChecklist: document.getElementById('btn-new-checklist'),

  // Editor
  editorModal: document.getElementById('editor-modal'),
  editorSheet: document.getElementById('editor-sheet'),
  btnCloseEditor: document.getElementById('btn-close-editor'),
  btnSaveExplicit: document.getElementById('btn-save-explicit'),
  btnTypeNote: document.getElementById('btn-type-note'),
  btnTypeChecklist: document.getElementById('btn-type-checklist'),
  btnTogglePin: document.getElementById('btn-toggle-pin'),
  btnToggleNotify: document.getElementById('btn-toggle-notify'),
  btnDeleteNote: document.getElementById('btn-delete-note'),
  editorCategory: document.getElementById('editor-category'),
  editorTitleInput: document.getElementById('editor-title-input'),
  editorContentInput: document.getElementById('editor-content-input'),
  checklistEditorArea: document.getElementById('checklist-editor-area'),
  newCheckItemInput: document.getElementById('new-check-item-input'),
  btnAddCheckItem: document.getElementById('btn-add-check-item'),
  checklistProgressWrap: document.getElementById('checklist-progress-wrap'),
  checklistProgressFill: document.getElementById('checklist-progress-fill'),
  checklistProgressText: document.getElementById('checklist-progress-text'),
  btnClearCompleted: document.getElementById('btn-clear-completed'),
  editorChecklistItems: document.getElementById('editor-checklist-items'),
  editorAttribution: document.getElementById('editor-attribution'),

  // Modal Categorias
  categoriesModal: document.getElementById('categories-modal'),
  btnCloseCategories: document.getElementById('btn-close-categories'),
  formAddCategory: document.getElementById('form-add-category'),
  catEmojiInput: document.getElementById('cat-emoji-input'),
  catNameInput: document.getElementById('cat-name-input'),
  manageCategoriesList: document.getElementById('manage-categories-list'),

  // Modal Conta
  accountModal: document.getElementById('account-modal'),
  btnCloseAccount: document.getElementById('btn-close-account'),
  accountAvatar: document.getElementById('account-avatar'),
  accountPersonaName: document.getElementById('account-persona-name'),
  accountEmail: document.getElementById('account-email'),
  btnLogout: document.getElementById('btn-logout'),

  toast: document.getElementById('toast')
};

// ============================================================================
// INICIALIZAÇÃO E PWA
// ============================================================================
function initApp() {
  initTheme();
  registerServiceWorker();
  setupInstallPrompts();
  bindEvents();

  store.onAuthChange = handleAuthChange;
  store.onNotesChange = (notes) => {
    if (notesInitialized) detectAndNotify(allNotes, notes);
    notesInitialized = true;
    allNotes = notes;
    renderNotes();
  };
  store.onCategoriesChange = (cats) => {
    categories = cats;
    if (activeCategory !== 'all' && !categories.some((c) => c.id === activeCategory)) {
      activeCategory = 'all';
    }
    renderCategoriesBar();
    renderCategoryOptions();
    renderManageCategoriesList();
    renderNotes();
  };
  store.onSyncStatus = (status, label) => {
    el.syncBadge.dataset.status = status;
    el.syncText.textContent = label;
  };

  renderCategoriesBar();
  store.init();
}

function registerServiceWorker() {
  if ('serviceWorker' in navigator) {
    window.addEventListener('load', () => {
      navigator.serviceWorker.register('./sw.js').catch((err) => {
        console.warn('Service Worker não registrado:', err);
      });
    });
  }
}

function setupInstallPrompts() {
  window.addEventListener('beforeinstallprompt', (e) => {
    e.preventDefault();
    deferredInstallPrompt = e;
    el.btnInstallPwa.classList.remove('hidden');
  });

  window.addEventListener('appinstalled', () => {
    deferredInstallPrompt = null;
    el.btnInstallPwa.classList.add('hidden');
    showToast('Aplicativo instalado na tela inicial!');
  });

  // Dica para Safari iOS quando não estiver rodando em modo standalone
  const isIos = /iphone|ipad|ipod/i.test(navigator.userAgent);
  const isStandalone =
    window.matchMedia('(display-mode: standalone)').matches || window.navigator.standalone === true;
  if (isIos && !isStandalone && !localStorage.getItem('mj_hide_ios_tip')) {
    el.iosInstallTip.classList.remove('hidden');
  }
}

// ============================================================================
// TEMA CLARO / ESCURO
// ============================================================================
function initTheme() {
  const saved = localStorage.getItem('mj_theme');
  const prefersDark = window.matchMedia('(prefers-color-scheme: dark)').matches;
  applyTheme(saved || (prefersDark ? 'dark' : 'light'));
}

function applyTheme(theme) {
  document.documentElement.setAttribute('data-theme', theme);
  localStorage.setItem('mj_theme', theme);
  el.iconMoon.classList.toggle('hidden', theme === 'dark');
  el.iconSun.classList.toggle('hidden', theme !== 'dark');
  const metaTheme = document.getElementById('meta-theme-color');
  if (metaTheme) {
    metaTheme.setAttribute('content', theme === 'dark' ? '#141918' : '#00544A');
  }
}

// ============================================================================
// AUTENTICAÇÃO E PERFIL (MAY / JOHN)
// ============================================================================
function handleAuthChange(user, state, errorMessage) {
  el.authError.classList.add('hidden');

  if (errorMessage) {
    el.authError.textContent = errorMessage;
    el.authError.classList.remove('hidden');
  }

  if (state === 'unconfigured') {
    el.appShell.classList.add('hidden');
    el.authScreen.classList.remove('hidden');
    el.fbConfiguredActions.classList.add('hidden');
    el.fbUnconfiguredBox.classList.remove('hidden');
    return;
  }

  if (!user) {
    notesInitialized = false;
    el.appShell.classList.add('hidden');
    el.authScreen.classList.remove('hidden');
    el.fbConfiguredActions.classList.remove('hidden');
    el.fbUnconfiguredBox.classList.add('hidden');
    return;
  }

  // Usuário autenticado
  el.authScreen.classList.add('hidden');
  el.appShell.classList.remove('hidden');

  const persona = store.getPersona();
  if (!persona) {
    el.profileModal.classList.remove('hidden');
  } else {
    updatePersonaUI(persona);
  }
}

function updatePersonaUI(persona) {
  const name = persona || 'May';
  const initial = name.charAt(0).toUpperCase();

  el.btnUserMenu.dataset.persona = name;
  el.currentUserAvatar.textContent = initial;
  el.currentUserName.textContent = name;

  el.accountAvatar.textContent = initial;
  el.accountAvatar.dataset.persona = name;
  el.accountPersonaName.textContent = name;
  el.accountEmail.textContent = store.user?.email || '';

  document.querySelectorAll('.btn-switch-persona').forEach((btn) => {
    btn.classList.toggle('active', btn.dataset.persona === name);
  });
}

// ============================================================================
// RENDERIZAÇÃO DE CATEGORIAS E NOTAS
// ============================================================================
function renderCategoriesBar() {
  const chips = [
    { id: 'all', label: 'Todas' },
    ...categories.map((c) => ({ id: c.id, label: `${c.emoji} ${c.name}` }))
  ];

  el.categoriesList.innerHTML = '';
  chips.forEach((chip) => {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = `cat-chip${activeCategory === chip.id ? ' active' : ''}`;
    btn.textContent = chip.label;
    btn.addEventListener('click', () => {
      activeCategory = chip.id;
      renderCategoriesBar();
      renderNotes();
    });
    el.categoriesList.appendChild(btn);
  });
}

function renderCategoryOptions() {
  el.editorCategory.innerHTML = '';
  categories.forEach((cat) => {
    const opt = document.createElement('option');
    opt.value = cat.id;
    opt.textContent = `${cat.emoji} ${cat.name}`;
    el.editorCategory.appendChild(opt);
  });
}

function renderManageCategoriesList() {
  el.manageCategoriesList.innerHTML = '';
  categories.forEach((cat) => {
    const li = document.createElement('li');
    li.className = 'manage-cat-item';

    const label = document.createElement('span');
    label.textContent = `${cat.emoji} ${cat.name}`;
    li.appendChild(label);

    if (cat.isDefault) {
      const badge = document.createElement('span');
      badge.style.fontSize = '0.75rem';
      badge.style.color = 'var(--text-muted)';
      badge.textContent = 'Padrão';
      li.appendChild(badge);
    } else {
      const delBtn = document.createElement('button');
      delBtn.type = 'button';
      delBtn.className = 'btn-remove-item';
      delBtn.title = 'Remover pasta';
      delBtn.innerHTML = '&times;';
      delBtn.addEventListener('click', async () => {
        await store.deleteCategory(cat.id);
        showToast('Pasta removida');
      });
      li.appendChild(delBtn);
    }

    el.manageCategoriesList.appendChild(li);
  });
}

function getCategoryMeta(catId) {
  return categories.find((c) => c.id === catId) || { id: catId, name: 'Geral', emoji: '📝' };
}

function renderNotes() {
  const q = searchQuery.trim().toLowerCase();

  const filtered = allNotes.filter((note) => {
    if (activeCategory !== 'all' && note.category !== activeCategory) return false;
    if (!q) return true;

    const cat = getCategoryMeta(note.category);
    const inTitle = (note.title || '').toLowerCase().includes(q);
    const inContent = (note.content || '').toLowerCase().includes(q);
    const inCat = cat.name.toLowerCase().includes(q);
    const inItems = (note.items || []).some((i) => (i.text || '').toLowerCase().includes(q));
    return inTitle || inContent || inCat || inItems;
  });

  const pinned = filtered.filter((n) => n.pinned);
  const others = filtered.filter((n) => !n.pinned);

  el.pinnedGrid.innerHTML = '';
  el.notesGrid.innerHTML = '';

  pinned.forEach((note) => el.pinnedGrid.appendChild(createNoteCard(note)));
  others.forEach((note) => el.notesGrid.appendChild(createNoteCard(note)));

  el.pinnedSection.classList.toggle('hidden', pinned.length === 0);
  el.othersSection.classList.toggle('hidden', others.length === 0);
  el.othersLabel.classList.toggle('hidden', pinned.length === 0 || others.length === 0);

  if (filtered.length === 0) {
    el.emptyState.classList.remove('hidden');
    if (q) {
      el.emptyTitle.textContent = 'Nenhum resultado encontrado';
      el.emptySubtitle.textContent = `Não encontramos notas com "${searchQuery}".`;
    } else {
      el.emptyTitle.textContent = 'Nenhuma nota nesta pasta ainda';
      el.emptySubtitle.textContent = 'Toque em "Nova Nota" ou "Nova Lista" abaixo para criar.';
    }
  } else {
    el.emptyState.classList.add('hidden');
  }
}

function createNoteCard(note) {
  const card = document.createElement('article');
  card.className = 'note-card';
  card.dataset.color = note.color || 'default';

  // Topo: Categoria + Pin
  const top = document.createElement('div');
  top.className = 'card-top';

  const cat = getCategoryMeta(note.category);
  const catSpan = document.createElement('span');
  catSpan.className = 'card-category';
  catSpan.textContent = `${cat.emoji} ${cat.name}`;
  top.appendChild(catSpan);

  const right = document.createElement('div');
  right.className = 'card-top-right';

  const bell = document.createElement('button');
  bell.type = 'button';
  bell.className = `bell-btn${note.notify ? ' active' : ''}`;
  bell.title = note.notify ? 'Avisos ligados' : 'Avisos desligados';
  bell.setAttribute('aria-pressed', String(Boolean(note.notify)));
  bell.innerHTML = BELL_SVG;
  bell.addEventListener('click', (e) => {
    e.stopPropagation();
    setNoteBell(note, !note.notify);
  });

  if (note.pinned) {
    const pin = document.createElement('span');
    pin.className = 'card-pin-badge';
    pin.textContent = '📌';
    right.appendChild(pin);
  }
  right.appendChild(bell);
  top.appendChild(right);
  card.appendChild(top);

  // Título
  if (note.title) {
    const h3 = document.createElement('h3');
    h3.className = 'card-title';
    h3.textContent = note.title;
    card.appendChild(h3);
  }

  // Conteúdo Checklist ou Texto
  if (note.type === 'checklist' && Array.isArray(note.items) && note.items.length > 0) {
    const total = note.items.length;
    const doneCount = note.items.filter((i) => i.done).length;
    const pct = Math.round((doneCount / total) * 100);

    const progress = document.createElement('div');
    progress.className = 'card-progress';
    progress.innerHTML = `
      <div class="card-progress-track">
        <div class="card-progress-bar" style="width: ${pct}%"></div>
      </div>
      <span class="card-progress-count">${doneCount}/${total}</span>
    `;
    card.appendChild(progress);

    const ul = document.createElement('ul');
    ul.className = 'card-checklist';

    const previewItems = note.items.slice(0, 5);
    previewItems.forEach((item) => {
      const li = document.createElement('li');
      li.className = `card-check-item${item.done ? ' done' : ''}`;

      const cb = document.createElement('input');
      cb.type = 'checkbox';
      cb.checked = Boolean(item.done);
      cb.addEventListener('click', async (e) => {
        e.stopPropagation();
        await store.toggleChecklistItem(note, item.id, cb.checked);
      });

      const txt = document.createElement('span');
      txt.textContent = item.text;

      li.appendChild(cb);
      li.appendChild(txt);
      ul.appendChild(li);
    });

    card.appendChild(ul);

    if (note.items.length > 5) {
      const more = document.createElement('div');
      more.className = 'card-more-items';
      more.textContent = `+ ${note.items.length - 5} item(ns)...`;
      card.appendChild(more);
    }
  } else if (note.content) {
    const p = document.createElement('p');
    p.className = 'card-text';
    p.textContent = note.content;
    card.appendChild(p);
  }

  // Rodapé: Quem criou/editou + horário
  const footer = document.createElement('div');
  footer.className = 'card-footer';

  const authorBadge = document.createElement('span');
  const lastAuthor = note.updatedBy || note.createdBy || 'May';
  authorBadge.className = 'author-tag';
  authorBadge.dataset.author = lastAuthor;

  if (note.createdBy && note.updatedBy && note.createdBy !== note.updatedBy) {
    authorBadge.textContent = `${note.createdBy} • ed. ${note.updatedBy}`;
  } else {
    authorBadge.textContent = lastAuthor;
  }

  const timeSpan = document.createElement('span');
  timeSpan.textContent = formatRelativeTime(note.updatedAt);

  footer.appendChild(authorBadge);
  footer.appendChild(timeSpan);
  card.appendChild(footer);

  card.addEventListener('click', () => openEditor(note));
  return card;
}

// ============================================================================
// EDITOR DE NOTA / LISTA
// ============================================================================
function openEditor(existingNote = null, defaultType = 'note') {
  renderCategoryOptions();

  const initialCat =
    existingNote?.category || (activeCategory !== 'all' ? activeCategory : categories[0]?.id || 'ideias');

  draft = existingNote
    ? JSON.parse(JSON.stringify(existingNote))
    : {
        id: null,
        type: defaultType,
        title: '',
        content: '',
        category: initialCat,
        color: 'default',
        pinned: false,
        notify: false,
        items: [],
        createdBy: store.getPersona() || 'May',
        createdAt: null
      };

  const LEGACY_COLOR_MAP = {
    rose: 'burgundy',
    lavender: 'burgundy',
    sage: 'emerald',
    sky: 'emerald'
  };
  if (draft.color && LEGACY_COLOR_MAP[draft.color]) {
    draft.color = LEGACY_COLOR_MAP[draft.color];
  }

  draftDirty = false;
  syncEditorDOMFromDraft();
  el.editorModal.classList.remove('hidden');

  setTimeout(() => {
    if (!existingNote) {
      if (defaultType === 'checklist') {
        el.editorTitleInput.focus();
      } else {
        el.editorTitleInput.focus();
      }
    }
  }, 60);
}

function syncEditorDOMFromDraft() {
  if (!draft) return;

  el.editorSheet.dataset.color = draft.color || 'default';
  el.editorCategory.value = draft.category;
  el.editorTitleInput.value = draft.title || '';
  el.editorContentInput.value = draft.content || '';
  el.btnTogglePin.classList.toggle('active', Boolean(draft.pinned));
  el.btnToggleNotify.classList.toggle('active', Boolean(draft.notify));
  el.btnDeleteNote.classList.toggle('hidden', !draft.id);

  document.querySelectorAll('.color-dot').forEach((dot) => {
    dot.classList.toggle('active', dot.dataset.color === (draft.color || 'default'));
  });

  const isChecklist = draft.type === 'checklist';
  el.btnTypeNote.classList.toggle('active', !isChecklist);
  el.btnTypeChecklist.classList.toggle('active', isChecklist);
  el.checklistEditorArea.classList.toggle('hidden', !isChecklist);
  el.editorContentInput.placeholder = isChecklist
    ? 'Observações extras (links, medidas, detalhes opcionais)...'
    : 'Escreva sua nota aqui...';
  el.editorContentInput.rows = isChecklist ? 3 : 9;

  renderEditorChecklist();
  updateEditorAttribution();
}

function updateEditorAttribution() {
  if (!draft || !draft.id) {
    const me = store.getPersona() || 'May';
    el.editorAttribution.textContent = `Criando como ${me}`;
    return;
  }
  const creator = draft.createdBy || 'May';
  const updater = draft.updatedBy || creator;
  const when = formatRelativeTime(draft.updatedAt);
  if (creator !== updater) {
    el.editorAttribution.textContent = `Criado por ${creator} • Editado por ${updater} (${when})`;
  } else {
    el.editorAttribution.textContent = `Por ${creator} • ${when}`;
  }
}

function renderEditorChecklist() {
  el.editorChecklistItems.innerHTML = '';
  const items = draft?.items || [];

  if (items.length === 0) {
    el.checklistProgressWrap.classList.add('hidden');
    return;
  }

  el.checklistProgressWrap.classList.remove('hidden');
  const doneCount = items.filter((i) => i.done).length;
  const pct = Math.round((doneCount / items.length) * 100);
  el.checklistProgressFill.style.width = `${pct}%`;
  el.checklistProgressText.textContent = `${doneCount} de ${items.length} concluído(s)`;
  el.btnClearCompleted.classList.toggle('hidden', doneCount === 0);

  items.forEach((item) => {
    const li = document.createElement('li');
    li.className = `editor-check-row${item.done ? ' done' : ''}`;

    const cb = document.createElement('input');
    cb.type = 'checkbox';
    cb.checked = Boolean(item.done);
    cb.addEventListener('change', () => {
      item.done = cb.checked;
      item.checkedBy = cb.checked ? store.getPersona() || 'May' : null;
      markDraftDirty();
      renderEditorChecklist();
    });

    const textInput = document.createElement('input');
    textInput.type = 'text';
    textInput.value = item.text;
    textInput.addEventListener('input', () => {
      item.text = textInput.value;
      markDraftDirty();
    });

    li.appendChild(cb);
    li.appendChild(textInput);

    if (item.done && item.checkedBy) {
      const byPill = document.createElement('span');
      byPill.className = 'check-by-pill';
      byPill.dataset.by = item.checkedBy;
      byPill.textContent = item.checkedBy;
      li.appendChild(byPill);
    }

    const removeBtn = document.createElement('button');
    removeBtn.type = 'button';
    removeBtn.className = 'btn-remove-item';
    removeBtn.innerHTML = '&times;';
    removeBtn.title = 'Remover item';
    removeBtn.addEventListener('click', () => {
      draft.items = draft.items.filter((i) => i.id !== item.id);
      markDraftDirty();
      renderEditorChecklist();
    });

    li.appendChild(removeBtn);
    el.editorChecklistItems.appendChild(li);
  });
}

function addChecklistItemFromInput() {
  const text = el.newCheckItemInput.value.trim();
  if (!text || !draft) return;

  draft.items.push({
    id: `chk_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
    text,
    done: false,
    checkedBy: null
  });

  el.newCheckItemInput.value = '';
  markDraftDirty();
  renderEditorChecklist();
  el.newCheckItemInput.focus();
}

function markDraftDirty() {
  if (!draft) return;
  draftDirty = true;
  clearTimeout(autosaveTimer);
  autosaveTimer = setTimeout(() => {
    persistDraftIfValid();
  }, 900);
}

async function persistDraftIfValid() {
  if (!draft || !draftDirty) return;

  // Se usuário digitou algo na caixinha de item e esqueceu de clicar em Adicionar, aproveita
  const pendingItemText = el.newCheckItemInput.value.trim();
  if (draft.type === 'checklist' && pendingItemText) {
    draft.items.push({
      id: `chk_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
      text: pendingItemText,
      done: false,
      checkedBy: null
    });
    el.newCheckItemInput.value = '';
  }

  const hasTitle = Boolean((draft.title || '').trim());
  const hasContent = Boolean((draft.content || '').trim());
  const hasItems = Array.isArray(draft.items) && draft.items.length > 0;

  if (!hasTitle && !hasContent && !hasItems) {
    return;
  }

  draftDirty = false;
  const saved = await store.saveNote(draft);
  draft.id = saved.id;
  draft.createdAt = saved.createdAt;
  draft.updatedAt = saved.updatedAt;
  draft.updatedBy = saved.updatedBy;
  el.btnDeleteNote.classList.remove('hidden');
  updateEditorAttribution();
}

async function closeAndSaveEditor() {
  clearTimeout(autosaveTimer);
  await persistDraftIfValid();
  draft = null;
  draftDirty = false;
  el.editorModal.classList.add('hidden');
}

// ============================================================================
// EVENTOS DA INTERFACE
// ============================================================================
function bindEvents() {
  // Login & Modo Local
  el.btnGoogleLogin.addEventListener('click', async () => {
    try {
      el.authError.classList.add('hidden');
      await store.signInWithGoogle();
    } catch (err) {
      console.error(err);
      el.authError.textContent = 'Falha no login Google. Verifique se o domínio está autorizado no Firebase Auth.';
      el.authError.classList.remove('hidden');
    }
  });

  el.btnDemoMode.addEventListener('click', () => {
    store.startLocalDemoMode();
  });

  el.btnOpenSetupHelp.addEventListener('click', () => {
    el.setupHelpModal.classList.remove('hidden');
  });
  el.btnCloseSetupHelp.addEventListener('click', () => {
    el.setupHelpModal.classList.add('hidden');
  });

  // Escolha de perfil May / John
  document.querySelectorAll('.persona-card').forEach((card) => {
    card.addEventListener('click', () => {
      const persona = card.dataset.persona;
      store.setPersona(persona);
      updatePersonaUI(persona);
      el.profileModal.classList.add('hidden');
      showToast(`Bem-vindo(a), ${persona}!`);
    });
  });

  // Instalar PWA
  el.btnInstallPwa.addEventListener('click', async () => {
    if (!deferredInstallPrompt) return;
    deferredInstallPrompt.prompt();
    await deferredInstallPrompt.userChoice;
    deferredInstallPrompt = null;
    el.btnInstallPwa.classList.add('hidden');
  });

  el.btnCloseIosTip.addEventListener('click', () => {
    el.iosInstallTip.classList.add('hidden');
    localStorage.setItem('mj_hide_ios_tip', '1');
  });

  // Tema
  el.btnThemeToggle.addEventListener('click', () => {
    const current = document.documentElement.getAttribute('data-theme');
    applyTheme(current === 'dark' ? 'light' : 'dark');
  });

  // Busca
  el.searchInput.addEventListener('input', () => {
    searchQuery = el.searchInput.value;
    el.btnClearSearch.classList.toggle('hidden', !searchQuery);
    renderNotes();
  });

  el.btnClearSearch.addEventListener('click', () => {
    searchQuery = '';
    el.searchInput.value = '';
    el.btnClearSearch.classList.add('hidden');
    renderNotes();
  });

  // FAB Criar Nota / Lista
  el.btnNewNote.addEventListener('click', () => openEditor(null, 'note'));
  el.btnNewChecklist.addEventListener('click', () => openEditor(null, 'checklist'));

  // Editor eventos
  el.btnCloseEditor.addEventListener('click', closeAndSaveEditor);
  el.btnSaveExplicit.addEventListener('click', closeAndSaveEditor);
  el.editorModal.addEventListener('click', (e) => {
    if (e.target === el.editorModal) closeAndSaveEditor();
  });

  el.btnTypeNote.addEventListener('click', () => {
    if (!draft) return;
    draft.type = 'note';
    markDraftDirty();
    syncEditorDOMFromDraft();
  });

  el.btnTypeChecklist.addEventListener('click', () => {
    if (!draft) return;
    draft.type = 'checklist';
    markDraftDirty();
    syncEditorDOMFromDraft();
    el.newCheckItemInput.focus();
  });

  el.btnTogglePin.addEventListener('click', () => {
    if (!draft) return;
    draft.pinned = !draft.pinned;
    el.btnTogglePin.classList.toggle('active', draft.pinned);
    markDraftDirty();
  });

  el.btnToggleNotify.addEventListener('click', async () => {
    if (!draft) return;
    draft.notify = !draft.notify;
    el.btnToggleNotify.classList.toggle('active', draft.notify);
    if (draft.notify) await ensureNotificationPermission();
    if (draft.id) {
      await store.setNotify(draft.id, draft.notify);
    } else {
      markDraftDirty();
    }
    showToast(draft.notify ? '🔔 Avisos ligados' : '🔕 Avisos desligados');
  });

  el.btnDeleteNote.addEventListener('click', async () => {
    if (!draft?.id) return;
    if (!window.confirm('Tem certeza que deseja excluir esta nota?')) return;
    clearTimeout(autosaveTimer);
    const idToDelete = draft.id;
    draft = null;
    draftDirty = false;
    el.editorModal.classList.add('hidden');
    await store.deleteNote(idToDelete);
    showToast('Nota excluída');
  });

  el.editorCategory.addEventListener('change', () => {
    if (!draft) return;
    draft.category = el.editorCategory.value;
    markDraftDirty();
  });

  document.querySelectorAll('.color-dot').forEach((dot) => {
    dot.addEventListener('click', () => {
      if (!draft) return;
      draft.color = dot.dataset.color;
      el.editorSheet.dataset.color = draft.color;
      document.querySelectorAll('.color-dot').forEach((d) =>
        d.classList.toggle('active', d.dataset.color === draft.color)
      );
      markDraftDirty();
    });
  });

  el.editorTitleInput.addEventListener('input', () => {
    if (!draft) return;
    draft.title = el.editorTitleInput.value;
    markDraftDirty();
  });

  el.editorContentInput.addEventListener('input', () => {
    if (!draft) return;
    draft.content = el.editorContentInput.value;
    markDraftDirty();
  });

  el.btnAddCheckItem.addEventListener('click', addChecklistItemFromInput);
  el.newCheckItemInput.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') {
      e.preventDefault();
      addChecklistItemFromInput();
    }
  });

  el.btnClearCompleted.addEventListener('click', () => {
    if (!draft) return;
    draft.items = (draft.items || []).filter((i) => !i.done);
    markDraftDirty();
    renderEditorChecklist();
  });

  // Gerenciar Categorias
  el.btnManageCategories.addEventListener('click', () => {
    renderManageCategoriesList();
    el.categoriesModal.classList.remove('hidden');
  });
  el.btnCloseCategories.addEventListener('click', () => {
    el.categoriesModal.classList.add('hidden');
  });
  el.categoriesModal.addEventListener('click', (e) => {
    if (e.target === el.categoriesModal) el.categoriesModal.classList.add('hidden');
  });

  el.formAddCategory.addEventListener('submit', async (e) => {
    e.preventDefault();
    const name = el.catNameInput.value.trim();
    const emoji = el.catEmojiInput.value.trim() || '📁';
    if (!name) return;
    await store.addCategory(name, emoji);
    el.catNameInput.value = '';
    showToast(`Pasta "${name}" criada!`);
  });

  // Modal Conta / Perfil
  el.btnUserMenu.addEventListener('click', () => {
    updatePersonaUI(store.getPersona() || 'May');
    el.accountModal.classList.remove('hidden');
  });
  el.btnCloseAccount.addEventListener('click', () => {
    el.accountModal.classList.add('hidden');
  });
  el.accountModal.addEventListener('click', (e) => {
    if (e.target === el.accountModal) el.accountModal.classList.add('hidden');
  });

  document.querySelectorAll('.btn-switch-persona').forEach((btn) => {
    btn.addEventListener('click', () => {
      const persona = btn.dataset.persona;
      store.setPersona(persona);
      updatePersonaUI(persona);
      showToast(`Perfil alterado para ${persona}`);
    });
  });

  el.btnLogout.addEventListener('click', async () => {
    el.accountModal.classList.add('hidden');
    await store.signOut();
  });
}

// ============================================================================
// UTILITÁRIOS
// ============================================================================
function formatRelativeTime(timestamp) {
  if (!timestamp) return 'agora';
  const diffSec = Math.floor((Date.now() - timestamp) / 1000);
  if (diffSec < 45) return 'agora';
  const diffMin = Math.floor(diffSec / 60);
  if (diffMin < 60) return `há ${diffMin} min`;
  const diffHours = Math.floor(diffMin / 60);
  if (diffHours < 24) return `há ${diffHours}h`;
  const diffDays = Math.floor(diffHours / 24);
  if (diffDays === 1) return 'ontem';
  if (diffDays < 7) return `há ${diffDays} dias`;
  return new Date(timestamp).toLocaleDateString('pt-BR', { day: '2-digit', month: 'short' });
}

let toastTimer = null;
function showToast(msg) {
  el.toast.textContent = msg;
  el.toast.classList.remove('hidden');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => {
    el.toast.classList.add('hidden');
  }, 2400);
}

// ---------------------- NOTIFICAÇÕES (SININHO) ----------------------
const BELL_SVG =
  '<svg viewBox="0 0 24 24" width="17" height="17" fill="none" stroke="currentColor" stroke-width="2"><path d="M18 8a6 6 0 10-12 0c0 7-3 9-3 9h18s-3-2-3-9M13.73 21a2 2 0 01-3.46 0"/></svg>';

async function ensureNotificationPermission() {
  if (!('Notification' in window)) {
    showToast('Este navegador não suporta notificações');
    return false;
  }
  if (Notification.permission === 'granted') return true;
  if (Notification.permission === 'denied') {
    showToast('Notificações bloqueadas: libere nas configurações do site');
    return false;
  }
  const result = await Notification.requestPermission();
  return result === 'granted';
}

async function setNoteBell(note, value) {
  if (value) await ensureNotificationPermission();
  await store.setNotify(note.id, value);
  showToast(value ? '🔔 Avisos ligados' : '🔕 Avisos desligados');
}

function detectAndNotify(oldNotes, newNotes) {
  const me = store.getPersona();
  const oldMap = new Map(oldNotes.map((n) => [n.id, n]));
  newNotes.forEach((n) => {
    if (!n.notify || !n.updatedBy || n.updatedBy === me) return;
    const old = oldMap.get(n.id);
    if (old && (n.updatedAt || 0) <= (old.updatedAt || 0)) return;
    pushNotification(n.id, describeChange(old, n));
  });
}

function describeChange(old, n) {
  const who = n.updatedBy;
  const title = n.title || 'Sem título';
  const isList = n.type === 'checklist';

  if (!old) {
    return isList
      ? `${who} criou a lista "${title}" (${(n.items || []).length} itens)`
      : `${who} criou a nota "${title}"`;
  }

  if (isList) {
    const oldIds = new Set((old.items || []).map((i) => i.id));
    const added = (n.items || []).filter((i) => !oldIds.has(i.id));
    if (added.length) {
      const names = added.map((i) => i.text).join(', ');
      return `${who} adicionou "${names}" em "${title}"`;
    }
    const oldDone = new Map((old.items || []).map((i) => [i.id, i.done]));
    const checked = (n.items || []).filter((i) => i.done && oldDone.get(i.id) === false);
    if (checked.length) {
      return `${who} marcou "${checked.map((i) => i.text).join(', ')}" em "${title}"`;
    }
  }
  return `${who} editou "${title}"`;
}

function pushNotification(noteId, body) {
  if (document.visibilityState === 'visible') {
    showToast(`🔔 ${body}`);
    return;
  }
  if (!('Notification' in window) || Notification.permission !== 'granted') return;
  if (!('serviceWorker' in navigator)) return;
  navigator.serviceWorker.ready.then((reg) => {
    reg.showNotification('May & John', {
      body,
      icon: './icons/icon-192.png',
      badge: './icons/icon-192.png',
      tag: noteId,
      renotify: true
    });
  });
}

initApp();
