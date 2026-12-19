// Calcula o resumo da última mudança de uma nota (usado nas notificações).
// prev: versão anterior salva (ou undefined se a nota é nova); next: payload novo.

function shorten(text, max = 60) {
  const t = String(text || '').trim();
  return t.length > max ? `${t.slice(0, max - 1)}…` : t;
}

export function computeLastChange(prev, next, by, now = Date.now()) {
  const title = shorten(next.title) || 'Sem título';
  const isList = next.type === 'checklist';
  const id = `${now}_${Math.random().toString(36).slice(2, 8)}`;
  const make = (kind, text) => ({ id, by, kind, text, at: now });

  if (!prev) {
    return isList
      ? make('created', `${by} criou a lista "${title}" (${(next.items || []).length} itens)`)
      : make('created', `${by} criou a nota "${title}"`);
  }

  if (isList) {
    const prevItems = prev.items || [];
    const nextItems = next.items || [];
    const prevIds = new Set(prevItems.map((i) => i.id));
    const added = nextItems.filter((i) => !prevIds.has(i.id));
    if (added.length) {
      const names = shorten(added.map((i) => i.text).join(', '), 80);
      return make('items_added', `${by} adicionou "${names}" em "${title}"`);
    }
    const prevDone = new Map(prevItems.map((i) => [i.id, Boolean(i.done)]));
    const checked = nextItems.filter((i) => i.done && prevDone.get(i.id) === false);
    if (checked.length === 1) {
      return make('items_checked', `${by} marcou "${shorten(checked[0].text)}" em "${title}"`);
    }
    if (checked.length > 1) {
      return make('items_checked', `${by} marcou ${checked.length} itens em "${title}"`);
    }
  }

  return make('edited', `${by} editou "${title}"`);
}
