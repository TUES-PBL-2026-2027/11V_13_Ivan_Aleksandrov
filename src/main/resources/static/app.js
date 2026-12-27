const dlg = document.getElementById('main-dialog');
const dlgBody = document.getElementById('dialog-body');
const chat = document.getElementById('chat');

async function load(box, url) {
  box.dataset.url = url;
  box.innerHTML = '<div class="spinner" role="status" aria-label="Loading"></div>';
  let html = '<p class="muted">Could not load. Try again.</p>';
  try {
    const res = await fetch(url);
    if (res.status < 500) html = await res.text();
  } catch (err) { /* offline: the message above is shown */ }
  if (box.dataset.url === url) box.innerHTML = html; // not if closed or replaced meanwhile
}

function toggleChat() {
  const open = chat.classList.toggle('open');
  const toggle = document.getElementById('chat-toggle');
  toggle.setAttribute('aria-expanded', open);
  (open ? chat.querySelector('textarea') : toggle).focus();
}

document.addEventListener('click', async (e) => {
  const open = e.target.closest('[data-open]');
  if (open) {
    if (!dlg.open) dlg.showModal();
    return load(dlgBody, open.dataset.open);
  }
  const dialog = e.target.closest('[data-dialog]');
  if (dialog) return document.getElementById(dialog.dataset.dialog).showModal();
  if (e.target.closest('[data-close]')) return e.target.closest('dialog').close();
  if (e.target.closest('#chat-toggle, #chat .close')) return toggleChat();
  const leaf = e.target.closest('.leaf');
  if (leaf) {
    document.querySelectorAll('.leaf.selected').forEach((b) => b.classList.remove('selected'));
    leaf.classList.add('selected');
    const view = document.getElementById('zeron-view');
    await load(view, `/zeron/node?path=${encodeURIComponent(leaf.dataset.node)}`);
    view.scrollIntoView({ block: 'nearest' });
  }
});

document.querySelector('dialog[data-now]')?.showModal();

document.addEventListener('keydown', (e) => {
  if (e.key === 'Escape' && chat?.classList.contains('open') && !document.querySelector('dialog[open]')) toggleChat();
});

document.getElementById('tree-search')?.addEventListener('input', (e) => {
  const q = e.target.value.trim().toLowerCase();
  document.querySelectorAll('.leaf').forEach((b) => { b.closest('li').hidden = !!q && !b.dataset.text.includes(q); });
  document.querySelectorAll('[data-group]').forEach((g) => { g.hidden = !!q && !g.querySelector('li:not([hidden])'); });
});

document.querySelector('[data-chat]')?.addEventListener('submit', async (e) => {
  e.preventDefault();
  const form = e.currentTarget;
  const log = document.getElementById('chat-log');
  const text = form.prompt.value.trim();
  if (!text) return;
  const body = new FormData(form); // before the text box is cleared
  log.insertAdjacentHTML('beforeend', '<div class="card"><b>You</b><pre class="reply"></pre></div><p class="muted">Thinking…</p>');
  const answer = log.lastElementChild;
  answer.previousElementSibling.querySelector('pre').textContent = text;
  answer.scrollIntoView();
  form.prompt.value = '';
  try {
    const res = await fetch('/prompt', { method: 'POST', body });
    if (!res.ok || res.redirected) throw new Error(res.status); // redirected: signed out
    answer.outerHTML = await res.text();
  } catch (err) {
    answer.textContent = 'Could not send. Reload the page and try again.';
    form.prompt.value ||= text;
  }
  answer.scrollIntoView();
});

// A confirmation form that is submitted is saved; one that is closed without OK goes to Pending.
// The dialog exists only on pages inside the app frame, not on the login page.
dlgBody?.addEventListener('submit', (e) => { e.target.dataset.submitted = '1'; });

dlg?.addEventListener('close', async () => {
  const form = dlgBody.querySelector('form[data-confirm]');
  const body = form && !form.dataset.submitted && new FormData(form);
  dlgBody.dataset.url = dlgBody.innerHTML = '';
  if (!body) return;
  try {
    const res = await fetch('/pending', { method: 'POST', body });
    if (!res.ok || res.redirected) throw new Error(res.status);
    const list = await (await fetch('/pending')).text();
    document.querySelector('[data-open="/pending"]').textContent = `Pending (${list.split('data-open="').length - 1})`;
  } catch (err) {
    alert('Could not save to Pending. Reload the page and try again.');
  }
});

// While emails are analysed in the background, refresh the list, but never while a dialog or the chat is open.
if (document.querySelector('[data-loading]')) {
  setInterval(() => { if (!document.querySelector('dialog[open], .chat.open')) location.reload(); }, 3000);
}
