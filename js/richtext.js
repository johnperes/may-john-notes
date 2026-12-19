// Utilitários de texto rico: sanitização, conversão para texto puro e sintaxe do WhatsApp.

const ALLOWED_TAGS = new Set(['B', 'STRONG', 'I', 'EM', 'S', 'STRIKE', 'DEL', 'UL', 'OL', 'LI', 'BR', 'DIV', 'P']);
const DROP_TAGS = new Set(['SCRIPT', 'STYLE', 'IFRAME', 'OBJECT', 'EMBED', 'NOSCRIPT', 'TEMPLATE']);
const WA_MARKS = { B: '*', STRONG: '*', I: '_', EM: '_', S: '~', STRIKE: '~', DEL: '~' };

function escapeHtml(text) {
  return String(text)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;');
}

function parseHtml(html) {
  const doc = new DOMParser().parseFromString(`<body>${html || ''}</body>`, 'text/html');
  return doc.body;
}

// Mantém só as tags permitidas e remove todos os atributos.
export function sanitizeHtml(html) {
  const out = document.createElement('div');

  const walk = (src, dest) => {
    src.childNodes.forEach((node) => {
      if (node.nodeType === 3) {
        dest.appendChild(document.createTextNode(node.nodeValue));
      } else if (node.nodeType === 1) {
        const tag = node.tagName;
        if (DROP_TAGS.has(tag)) return;
        if (ALLOWED_TAGS.has(tag)) {
          const el = document.createElement(tag.toLowerCase());
          walk(node, el);
          dest.appendChild(el);
        } else {
          walk(node, dest);
        }
      }
    });
  };

  walk(parseHtml(html), out);
  return out.innerHTML;
}

// Converte texto puro (notas antigas) em HTML de linhas.
export function plainTextToHtml(text) {
  if (!text) return '';
  return String(text)
    .split('\n')
    .map((line) => `<div>${line ? escapeHtml(line) : '<br>'}</div>`)
    .join('');
}

function hasBlockChild(node) {
  return Array.from(node.children).some((c) => ['DIV', 'P', 'UL', 'OL'].includes(c.tagName));
}

function renderInline(node, marks) {
  if (node.nodeType === 3) return node.nodeValue;
  if (node.nodeType !== 1) return '';
  if (node.tagName === 'BR') return '\n';

  const inner = Array.from(node.childNodes)
    .map((child) => renderInline(child, marks))
    .join('');

  const mark = marks && WA_MARKS[node.tagName];
  if (!mark || !inner.trim()) return inner;

  // O WhatsApp não formata com espaço colado ao marcador: move espaços para fora
  const lead = inner.match(/^\s*/)[0];
  const trail = inner.match(/\s*$/)[0];
  return `${lead}${mark}${inner.trim()}${mark}${trail}`;
}

function inlineLine(node, marks) {
  return renderInline(node, marks).replace(/\n$/, '');
}

function renderBlocks(container, marks, lines) {
  let buf = null;
  const flush = () => {
    if (buf !== null) {
      lines.push(buf.replace(/\n$/, ''));
      buf = null;
    }
  };

  container.childNodes.forEach((node) => {
    const tag = node.nodeType === 1 ? node.tagName : '';
    if (tag === 'UL' || tag === 'OL') {
      flush();
      let n = 1;
      node.childNodes.forEach((li) => {
        if (li.nodeType === 1 && li.tagName === 'LI') {
          const prefix = tag === 'UL' ? '• ' : `${n++}. `;
          lines.push(prefix + inlineLine(li, marks));
        }
      });
    } else if (tag === 'DIV' || tag === 'P') {
      flush();
      if (hasBlockChild(node)) renderBlocks(node, marks, lines);
      else lines.push(inlineLine(node, marks));
    } else {
      buf = (buf || '') + renderInline(node, marks);
    }
  });
  flush();
}

function convert(html, marks) {
  const lines = [];
  renderBlocks(parseHtml(html), marks, lines);
  return lines.join('\n').replace(/\n{3,}/g, '\n\n').trim();
}

export function htmlToPlainText(html) {
  return convert(html, false);
}

export function htmlToWhatsApp(html) {
  return convert(html, true);
}

// Monta o texto final de compartilhar/copiar.
export function buildShareText(note) {
  const parts = [];
  const title = (note.title || '').trim();
  if (title) parts.push(`*${title}*`);

  if (note.type === 'checklist' && Array.isArray(note.items) && note.items.length) {
    parts.push(
      note.items.map((i) => `${i.done ? '☑' : '☐'} ${i.text}`).join('\n')
    );
  }

  const body = note.contentHtml
    ? htmlToWhatsApp(note.contentHtml)
    : (note.content || '').trim();
  if (body) parts.push(body);

  return parts.join('\n\n');
}
