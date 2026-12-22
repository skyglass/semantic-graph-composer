// Money Trail's page: each form calls one endpoint of the service, with JSON, so a page of another site cannot send
// these writes (the service allows no other site). Every answer names the release of the instance that gave it.
'use strict';

const show = (id, text, kind) => {
  const answer = document.getElementById(id);
  answer.textContent = text;
  answer.className = 'answer ' + (kind || '');
};

const reason = (body) => (body && (body.refusal || body.detail)) || 'no reason given';

const call = async (method, path, body) => {
  const response = await fetch(path, {
    method,
    headers: body ? { 'Content-Type': 'application/json' } : {},
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await response.text();
  let parsed = null;
  try { parsed = text ? JSON.parse(text) : null; } catch (ignored) { parsed = { detail: text }; }
  return { status: response.status, body: parsed };
};

const askRelease = async () => {
  try {
    const answer = await call('GET', '/release');
    document.getElementById('release').textContent = 'Release ' + answer.body.release;
  } catch (failed) {
    document.getElementById('release').textContent = 'Release: no answer';
  }
};

const fields = (form) => Object.fromEntries(new FormData(form).entries());

const sleep = (ms) => new Promise((done) => setTimeout(done, ms));

// A transfer the gateway has not applied yet is pending; it is booked once the bank stores it.
const follow = async (transferId) => {
  for (let asked = 0; asked < 30; asked++) {
    const answer = await call('GET', '/transfers/' + transferId);
    if (answer.status === 200 && answer.body.stored > 0) {
      show('send-transfer-answer', 'Booked: transfer ' + transferId + '.', 'booked');
      return;
    }
    show('send-transfer-answer', 'Pending: the gateway has not applied transfer ' + transferId + ' yet.', 'pending');
    await sleep(1000);
  }
};

const on = (id, handle) => document.getElementById(id).addEventListener('submit', async (event) => {
  event.preventDefault();
  try {
    await handle(fields(event.target));
  } catch (failed) {
    show(id + '-answer', 'Refused: the service did not answer (' + failed.message + ').', 'refused');
  }
  askRelease();
});

on('open-account', async (form) => {
  const answer = await call('POST', '/accounts', { accountNumber: form.accountNumber, balance: Number(form.balance) });
  if (answer.status === 201) {
    show('open-account-answer', 'Opened account ' + form.accountNumber + '.', 'booked');
  } else if (answer.status === 202) {
    show('open-account-answer', 'Pending: the gateway has not applied account ' + form.accountNumber + ' yet.', 'pending');
  } else {
    show('open-account-answer', 'Refused: ' + reason(answer.body), 'refused');
  }
});

on('send-transfer', async (form) => {
  const transferId = crypto.randomUUID();
  const answer = await call('PUT', '/transfers/' + transferId,
    { source: form.source, target: form.target, amount: Number(form.amount) });
  if (answer.status === 200) {
    show('send-transfer-answer', 'Booked: transfer ' + transferId + '.', 'booked');
  } else if (answer.status === 202) {
    await follow(transferId);
  } else {
    show('send-transfer-answer', 'Refused: ' + reason(answer.body), 'refused');
  }
});

on('look-up-balance', async (form) => {
  const answer = await call('GET', '/accounts/' + encodeURIComponent(form.accountNumber));
  show('look-up-balance-answer', answer.status === 200
    ? 'Account ' + form.accountNumber + ' holds ' + answer.body.balance + '.'
    : 'Refused: ' + reason(answer.body), answer.status === 200 ? '' : 'refused');
});

on('read-report', async (form) => {
  const table = document.getElementById('report');
  table.replaceChildren();
  const answer = await call('GET', '/reports/' + form.report);
  if (answer.status !== 200) {
    show('read-report-answer', 'Refused: ' + reason(answer.body), 'refused');
    return;
  }
  show('read-report-answer', answer.body.length + ' rows.');
  if (answer.body.length === 0) {
    return;
  }
  const columns = Object.keys(answer.body[0]);
  const head = table.insertRow();
  columns.forEach((column) => {
    const cell = document.createElement('th');
    cell.textContent = column;
    head.appendChild(cell);
  });
  answer.body.forEach((row) => {
    const line = table.insertRow();
    columns.forEach((column) => { line.insertCell().textContent = String(row[column]); });
  });
});

// The data tools: the service offers them only when its deployment turned them on (money-trail.demo-data); the
// header's toggle shows or hides them, and the page remembers the choice.
const dataTools = async () => {
  const answer = await call('GET', '/demo-data').catch(() => null);
  if (!answer || answer.status !== 200 || !answer.body.enabled) {
    return;
  }
  const toggle = document.getElementById('show-data-tools');
  const section = document.getElementById('data-tools');
  document.getElementById('data-tools-toggle').hidden = false;
  toggle.checked = localStorage.getItem('money-trail.data-tools') !== 'hidden';
  section.hidden = !toggle.checked;
  toggle.addEventListener('change', () => {
    section.hidden = !toggle.checked;
    localStorage.setItem('money-trail.data-tools', toggle.checked ? 'shown' : 'hidden');
  });
};

const tool = (id, ask, run, done) => document.getElementById(id).addEventListener('click', async () => {
  if (ask && !window.confirm(ask)) {
    return;
  }
  const buttons = document.querySelectorAll('#data-tools button');
  buttons.forEach((button) => { button.disabled = true; });
  show('data-tools-answer', 'Working: through the gateway...', 'pending');
  try {
    const answer = await run();
    show('data-tools-answer', answer.status === 200 ? done(answer.body) : 'Refused: ' + reason(answer.body),
      answer.status === 200 ? 'booked' : 'refused');
  } catch (failed) {
    show('data-tools-answer', 'Refused: the service did not answer (' + failed.message + ').', 'refused');
  } finally {
    buttons.forEach((button) => { button.disabled = false; });
    document.getElementById('report').replaceChildren();
    askRelease();
  }
});

tool('clean-up-data', 'Delete every account and transfer?', () => call('DELETE', '/demo-data'),
  (body) => 'Cleaned up: ' + body.removed + ' rows deleted.');

tool('rebuild-data', 'Delete every account and transfer, and write the sample data again?',
  () => call('POST', '/demo-data', {}),
  (body) => {
    // Fill the forms with the new sample accounts, so the next transfer or look-up uses them.
    const [first, second] = body.accounts;
    document.querySelector('#send-transfer [name=source]').value = first;
    document.querySelector('#send-transfer [name=target]').value = second;
    document.querySelector('#look-up-balance [name=accountNumber]').value = first;
    return 'Rebuilt at release ' + body.release + ': ' + body.removed + ' rows deleted, ' + body.accountsOpened
      + ' accounts opened (' + body.accounts.join(', ') + '), ' + body.transfersBooked + ' transfers booked.';
  });

askRelease();
dataTools();
