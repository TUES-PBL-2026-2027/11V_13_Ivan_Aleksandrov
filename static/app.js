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

document.addEventListener('click', (e) => {
  const open = e.target.closest('[data-open]');
  if (open) return openFragment(open.dataset.open);
  if (e.target.closest('[data-close]')) dlg.close();
});

// A confirmation form that is submitted is saved; one that is closed without OK goes to Pending.
dlgBody.addEventListener('submit', (e) => { e.target.dataset.submitted = '1'; });

dlg.addEventListener('close', () => {
  const form = dlgBody.querySelector('form[data-confirm]');
  if (form && !form.dataset.submitted) {
    fetch(`/pending/${encodeURIComponent(form.dataset.mail)}`, { method: 'POST', body: new FormData(form) });
  }
  dlgBody.innerHTML = '';
});

// Refresh every 15 minutes, but not while a dialog is open (that would lose unsaved input).
setInterval(() => { if (!dlg.open) location.reload(); }, 15 * 60 * 1000);

// While emails are still loading in the background, poll until they appear.
if (document.querySelector('[data-loading]')) setTimeout(() => location.reload(), 2000);
