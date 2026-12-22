const dlg = document.getElementById('main-dialog');
const dlgBody = document.getElementById('dialog-body');

async function openFragment(url) {
  dlgBody.innerHTML = '<div class="spinner"></div>';
  dlg.showModal();
  try {
    dlgBody.innerHTML = await (await fetch(url)).text();
  } catch (err) {
    dlgBody.innerHTML = '<p class="muted">Could not load. Try again.</p>';
  }
}

document.addEventListener('click', async (e) => {
  const open = e.target.closest('[data-open]');
  if (open) return openFragment(open.dataset.open);
  if (e.target.closest('[data-close]')) dlg.close();
  if (e.target.closest('#chat-toggle')) return document.getElementById('chat').classList.toggle('open');
  const leaf = e.target.closest('.leaf');
  if (leaf) {
    document.querySelectorAll('.leaf.selected').forEach((b) => b.classList.remove('selected'));
    leaf.classList.add('selected');
    const view = document.getElementById('zeron-view');
    view.innerHTML = await (await fetch(`/zeron/node?path=${encodeURIComponent(leaf.dataset.node)}`)).text();
  }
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
  log.insertAdjacentHTML('beforeend', '<div class="card"><b>You</b><pre class="reply"></pre></div>');
  log.lastElementChild.querySelector('pre').textContent = text;
  form.prompt.value = '';
  log.insertAdjacentHTML('beforeend', '<div class="muted">Thinking…</div>');
  const res = await fetch('/prompt', { method: 'POST', body });
  log.lastElementChild.remove();
  log.insertAdjacentHTML('beforeend', await res.text());
  log.lastElementChild.scrollIntoView();
});

// A confirmation form that is submitted is saved; one that is closed without OK goes to Pending.
// The dialog exists only on pages inside the app frame, not on the login page.
dlgBody?.addEventListener('submit', (e) => { e.target.dataset.submitted = '1'; });

dlg?.addEventListener('close', () => {
  const form = dlgBody.querySelector('form[data-confirm]');
  if (form && !form.dataset.submitted) {
    fetch('/pending', { method: 'POST', body: new FormData(form) });
  }
  dlgBody.innerHTML = '';
});


// While emails are analysed in the background, refresh the list, but never while a dialog is open.
if (document.querySelector('[data-loading]')) {
  setInterval(() => { if (!document.querySelector('dialog[open]')) location.reload(); }, 3000);
}
