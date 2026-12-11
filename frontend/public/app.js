'use strict';

/* Stockroom UI: a small hash-routed single-page app. All API data is rendered as text
   (never innerHTML), so nothing coming back from the server can inject markup. */

const $app = document.getElementById('app');
const $nav = document.getElementById('nav');
const $topbar = document.getElementById('topbar');
const $toast = document.getElementById('toast');

/* ------------------------------------------------------------------ helpers */

class ApiError extends Error {
  constructor(message, status, fieldErrors) {
    super(message);
    this.status = status;
    this.fieldErrors = fieldErrors || {};
  }
}

/** Tiny DOM builder: h('div', { class: 'x', onclick }, child, 'text', ...). */
function h(tag, attrs = {}, ...children) {
  const el = document.createElement(tag);
  for (const [key, value] of Object.entries(attrs)) {
    if (value === null || value === undefined || value === false) continue;
    if (key === 'class') el.className = value;
    else if (key.startsWith('on')) el.addEventListener(key.slice(2), value);
    else if (value === true) el.setAttribute(key, '');
    else el.setAttribute(key, value);
  }
  for (const child of children.flat()) {
    if (child === null || child === undefined || child === false) continue;
    el.append(child instanceof Node ? child : String(child));
  }
  return el;
}

const session = {
  get token() { return sessionStorage.getItem('token'); },
  get user() {
    try { return JSON.parse(sessionStorage.getItem('user') || 'null'); } catch { return null; }
  },
  set(token, user) {
    sessionStorage.setItem('token', token);
    sessionStorage.setItem('user', JSON.stringify(user));
  },
  clear() {
    sessionStorage.removeItem('token');
    sessionStorage.removeItem('user');
  },
};

let toastTimer;
function toast(message, kind = 'ok') {
  $toast.textContent = message;
  $toast.className = `toast show ${kind === 'error' ? 'error' : ''}`;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { $toast.className = 'toast'; }, 4500);
}

function go(path) {
  if (location.hash === `#${path}`) route();
  else location.hash = `#${path}`;
}

async function api(path, { method = 'GET', body, auth = true } = {}) {
  const headers = {};
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (auth && session.token) headers.Authorization = `Bearer ${session.token}`;

  let response;
  try {
    response = await fetch(path, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new ApiError('Cannot reach the server. Check your connection and try again.', 0);
  }

  const text = await response.text();
  let data = null;
  if (text) {
    try { data = JSON.parse(text); } catch { /* non-JSON body */ }
  }

  if (!response.ok) {
    if (response.status === 401 && auth && session.token) {
      // The token expired, was revoked by logout, or the backend restarted.
      session.clear();
      toast('Your session has ended. Sign in again.', 'error');
      go('/login');
    }
    throw new ApiError(data?.message || response.statusText || 'Request failed', response.status, data?.fieldErrors);
  }
  return data;
}

/* ------------------------------------------------------------------ form helpers */

function field({ label, name, type = 'text', value = '', hint, options, autocomplete, rows, attrs = {}, idPrefix = 'f' }) {
  const id = `${idPrefix}-${name}`;
  let input;
  if (type === 'select') {
    input = h('select', { id, name }, options.map((o) => h('option', { value: o.value ?? o, selected: (o.value ?? o) === value }, o.label ?? o)));
  } else if (type === 'textarea') {
    input = h('textarea', { id, name, rows: rows || 3 });
    input.value = value;
  } else {
    input = h('input', { id, name, type, autocomplete, ...attrs });
    input.value = value;
  }
  if (hint) input.setAttribute('aria-describedby', `${id}-hint`);
  return h('div', { class: 'field' },
    h('label', { for: id }, label),
    input,
    hint ? h('p', { class: 'hint', id: `${id}-hint` }, hint) : null,
    h('p', { class: 'field-error', 'data-error-for': name, role: 'alert' }),
  );
}

const formAlert = () => h('p', { class: 'alert alert-error', 'data-form-error': true, hidden: true, role: 'alert' });

function clearErrors(form) {
  form.querySelectorAll('[data-error-for]').forEach((el) => { el.textContent = ''; });
  const box = form.querySelector('[data-form-error]');
  box.textContent = '';
  box.hidden = true;
}

function showError(form, error) {
  let fieldMessages = 0;
  for (const [name, message] of Object.entries(error.fieldErrors || {})) {
    const el = form.querySelector(`[data-error-for="${CSS.escape(name)}"]`);
    if (el) { el.textContent = message; fieldMessages += 1; }
  }
  const box = form.querySelector('[data-form-error]');
  box.textContent = fieldMessages ? 'Fix the fields marked below.' : error.message;
  if (error.hint) box.append(' ', h('a', { href: error.hint.href }, error.hint.label));
  box.hidden = false;
}

/** Wires submit: blocks double-submits, clears old errors, and shows server errors under the fields. */
function bindForm(form, button, handler) {
  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    clearErrors(form);
    button.disabled = true;
    try {
      await handler(Object.fromEntries(new FormData(form)));
    } catch (error) {
      showError(form, error);
    } finally {
      button.disabled = false;
    }
  });
}

/* ------------------------------------------------------------------ auth views */

function authScreen(heading, intro, form, footer) {
  $app.classList.add('auth-main');
  $app.replaceChildren(h('div', { class: 'auth' },
    h('div', { class: 'auth-brand' },
      h('p', { class: 'wordmark', 'aria-hidden': 'true' }, 'Stockroom'),
      h('p', {}, 'Keep your product list in order.')),
    h('div', { class: 'auth-panel' }, h('div', {},
      h('h1', { tabindex: '-1' }, heading),
      h('p', { class: 'muted' }, intro),
      form,
      h('p', { class: 'auth-switch' }, footer)))));
}

function loginView() {
  const submit = h('button', { class: 'btn', type: 'submit' }, 'Sign in');
  const form = h('form', { class: 'form', novalidate: true },
    field({ label: 'Username', name: 'username', autocomplete: 'username' }),
    field({ label: 'Password', name: 'password', type: 'password', autocomplete: 'current-password' }),
    formAlert(),
    submit);

  bindForm(form, submit, async (values) => {
    try {
      const data = await api('/api/auth/login', { method: 'POST', body: values, auth: false });
      session.set(data.token, { username: data.username, userType: data.userType });
      go('/dashboard');
    } catch (error) {
      if (error.status === 403) {
        sessionStorage.setItem('pendingUser', values.username);
        error.hint = { href: '#/verify', label: 'Enter your OTP' };
      }
      throw error;
    }
  });

  authScreen('Sign in', 'Use the account you created on sign-up.', form,
    [ 'New here? ', h('a', { href: '#/signup' }, 'Create an account') ]);
}

function signupView() {
  const submit = h('button', { class: 'btn', type: 'submit' }, 'Create account');
  const form = h('form', { class: 'form', novalidate: true },
    field({ label: 'Username', name: 'username', autocomplete: 'username', hint: '8 to 50 characters.' }),
    field({ label: 'Email', name: 'email', type: 'email', autocomplete: 'email', hint: 'Must contain @ and _.' }),
    field({
      label: 'Password', name: 'password', type: 'password', autocomplete: 'new-password',
      hint: '8 to 12 characters with an uppercase letter, a lowercase letter, a number and a special character.',
    }),
    field({ label: 'Account type', name: 'userType', type: 'select', options: ['Standard User', 'Administrator'] }),
    formAlert(),
    submit);

  bindForm(form, submit, async (values) => {
    const data = await api('/api/auth/signup', { method: 'POST', body: values, auth: false });
    sessionStorage.setItem('pendingUser', data.username);
    if (data.otpRequired) {
      toast('Account created. Enter the OTP to activate it.');
      go('/verify');
    } else {
      toast('Account created. You can sign in now.');
      go('/login');
    }
  });

  authScreen('Create your account', 'Sign-up is not available in every country.', form,
    [ 'Already registered? ', h('a', { href: '#/login' }, 'Sign in') ]);
}

function verifyView() {
  const username = sessionStorage.getItem('pendingUser') || '';
  const submit = h('button', { class: 'btn', type: 'submit' }, 'Verify account');
  const resend = h('button', { class: 'btn btn-secondary', type: 'button' }, 'Send a new OTP');
  const form = h('form', { class: 'form', novalidate: true },
    field({ label: 'Username', name: 'username', value: username, autocomplete: 'username' }),
    field({
      label: 'One-time password', name: 'otp', autocomplete: 'one-time-code',
      attrs: { inputmode: 'numeric', maxlength: '6' },
      hint: 'In development the OTP is printed in the backend console.',
    }),
    formAlert(),
    h('div', { class: 'btn-row' }, submit, resend));

  bindForm(form, submit, async (values) => {
    const data = await api('/api/auth/verify-otp', { method: 'POST', body: values, auth: false });
    sessionStorage.removeItem('pendingUser');
    toast(data.message);
    go('/login');
  });

  resend.addEventListener('click', async () => {
    clearErrors(form);
    const name = form.elements.username.value.trim();
    if (!name) { showError(form, new ApiError('Enter your username first.', 400)); return; }
    resend.disabled = true;
    try {
      const data = await api('/api/auth/resend-otp', { method: 'POST', body: { username: name }, auth: false });
      toast(data.message);
    } catch (error) {
      showError(form, error);
    } finally {
      resend.disabled = false;
    }
  });

  authScreen('Verify your account', 'Enter the 6-digit code to activate your account.', form,
    [ h('a', { href: '#/login' }, 'Back to sign in') ]);
}

async function logout() {
  let message = 'You have been signed out.';
  try {
    const data = await api('/api/auth/logout', { method: 'POST' });
    message = data.message;
  } catch { /* the token is useless either way; clear it locally */ }
  session.clear();
  toast(message);
  go('/login');
}

/* ------------------------------------------------------------------ signed-in views */

function page(...children) {
  $app.classList.remove('auth-main');
  $app.replaceChildren(...children);
}

async function dashboardView() {
  const user = session.user;
  const heading = h('h1', { tabindex: '-1' }, 'Dashboard');
  const status = h('p', {}, 'Loading…');
  const links = h('div', { class: 'btn-row' },
    h('a', { class: 'btn', href: '#/products' }, 'Open products'),
    user.userType === 'Administrator' ? h('a', { class: 'btn btn-secondary', href: '#/settings' }, 'Open settings') : null);
  page(heading, h('div', { class: 'card stack' }, status, h('p', { class: 'muted' }, `Signed in as ${user.userType}.`), links));
  try {
    const data = await api('/api/dashboard');
    heading.textContent = data.message;
    status.textContent = 'You can manage products from here.';
  } catch (error) {
    status.textContent = error.message;
  }
}

async function settingsView() {
  const heading = h('h1', { tabindex: '-1' }, 'Settings');
  const body = h('div', { class: 'card' }, h('p', {}, 'Loading…'));
  page(heading, body);
  try {
    const data = await api('/api/settings');
    body.replaceChildren(h('p', { class: 'alert alert-ok' }, data.message));
  } catch (error) {
    const message = error.status === 403 ? 'Only administrators can open settings.' : error.message;
    body.replaceChildren(h('p', { class: 'alert alert-error' }, message));
  }
}

const SORT_OPTIONS = [
  { value: 'id', label: 'Date added' },
  { value: 'name', label: 'Name' },
  { value: 'price', label: 'Price' },
  { value: 'quantity', label: 'Quantity' },
  { value: 'category', label: 'Category' },
  { value: 'updatedAt', label: 'Last updated' },
];

function productsView() {
  const state = { page: 0, size: 10, sortBy: 'id', direction: 'asc', name: '', category: '', minPrice: '', maxPrice: '' };
  let editing = null;

  const results = h('div', { 'aria-live': 'polite' });
  const formCard = h('section', { class: 'card', 'aria-labelledby': 'product-form-title' });

  /* ---- filters ---- */
  const filterField = (options) => field({ ...options, idPrefix: 'flt' });
  const filterButton = h('button', { class: 'btn btn-secondary', type: 'submit' }, 'Apply filters');
  const filters = h('form', { class: 'filters', novalidate: true },
    filterField({ label: 'Name contains', name: 'name' }),
    filterField({ label: 'Category', name: 'category' }),
    filterField({ label: 'Minimum price', name: 'minPrice', type: 'number', attrs: { step: '0.01', min: '0' } }),
    filterField({ label: 'Maximum price', name: 'maxPrice', type: 'number', attrs: { step: '0.01', min: '0' } }),
    filterField({ label: 'Sort by', name: 'sortBy', type: 'select', options: SORT_OPTIONS }),
    filterField({ label: 'Order', name: 'direction', type: 'select', options: [{ value: 'asc', label: 'Ascending' }, { value: 'desc', label: 'Descending' }] }),
    filterField({ label: 'Per page', name: 'size', type: 'select', options: ['5', '10', '25', '50'], value: '10' }),
    h('div', {}, filterButton));
  filters.addEventListener('submit', (event) => {
    event.preventDefault();
    Object.assign(state, Object.fromEntries(new FormData(filters)), { page: 0 });
    load();
  });

  /* ---- list ---- */
  async function load() {
    const query = new URLSearchParams();
    for (const [key, value] of Object.entries(state)) {
      if (value !== '' && value !== null) query.set(key, value);
    }
    results.replaceChildren(h('p', { class: 'muted' }, 'Loading products…'));
    try {
      renderResults(await api(`/api/products?${query}`));
    } catch (error) {
      results.replaceChildren(h('p', { class: 'alert alert-error' }, error.message));
    }
  }

  function renderResults(data) {
    if (data.content.length === 0) {
      results.replaceChildren(h('p', { class: 'empty muted' },
        data.totalElements === 0 ? 'No products match. Add one using the form.' : 'This page is empty. Go back a page.'));
      return;
    }
    const rows = data.content.map((product) => h('tr', {},
      h('td', {}, product.name, product.description ? h('span', { class: 'sub' }, product.description) : null),
      h('td', {}, product.category || ''),
      h('td', { class: 'num' }, Number(product.price).toFixed(2)),
      h('td', { class: 'num' }, product.quantity),
      h('td', {}, h('div', { class: 'btn-row' },
        h('button', { class: 'btn btn-secondary btn-small', type: 'button', onclick: () => startEdit(product) }, 'Edit'),
        h('button', { class: 'btn btn-danger btn-small', type: 'button', onclick: () => remove(product) }, 'Delete')))));

    const previous = h('button', { class: 'btn btn-secondary btn-small', type: 'button', disabled: data.first, onclick: () => { state.page -= 1; load(); } }, 'Previous');
    const next = h('button', { class: 'btn btn-secondary btn-small', type: 'button', disabled: data.last, onclick: () => { state.page += 1; load(); } }, 'Next');

    results.replaceChildren(
      h('div', { class: 'table-wrap' }, h('table', {},
        h('thead', {}, h('tr', {},
          h('th', { scope: 'col' }, 'Name'), h('th', { scope: 'col' }, 'Category'),
          h('th', { scope: 'col', class: 'num' }, 'Price'), h('th', { scope: 'col', class: 'num' }, 'Qty'),
          h('th', { scope: 'col' }, 'Actions')),
        ), h('tbody', {}, rows))),
      h('div', { class: 'pager' },
        h('span', { class: 'status' }, `Page ${data.page + 1} of ${data.totalPages}, ${data.totalElements} ${data.totalElements === 1 ? 'product' : 'products'}`),
        previous, next));
  }

  async function remove(product) {
    if (!window.confirm(`Delete "${product.name}"? This cannot be undone.`)) return;
    try {
      await api(`/api/products/${product.id}`, { method: 'DELETE' });
      toast('Product deleted');
      if (editing && editing.id === product.id) editing = null;
      renderForm();
      load();
    } catch (error) {
      toast(error.message, 'error');
    }
  }

  /* ---- create / edit form ---- */
  function startEdit(product) {
    editing = product;
    renderForm();
    formCard.scrollIntoView({ block: 'nearest' });
    formCard.querySelector('input').focus();
  }

  function renderForm() {
    const isEdit = editing !== null;
    const submit = h('button', { class: 'btn', type: 'submit' }, isEdit ? 'Save changes' : 'Add product');
    const cancel = h('button', { class: 'btn btn-secondary', type: 'button', onclick: () => { editing = null; renderForm(); } }, 'Cancel');
    const form = h('form', { class: 'form', novalidate: true },
      field({ label: 'Name', name: 'name', value: editing?.name ?? '' }),
      field({ label: 'Description', name: 'description', type: 'textarea', value: editing?.description ?? '' }),
      field({ label: 'Price', name: 'price', type: 'number', value: editing ? String(editing.price) : '', attrs: { step: '0.01', min: '0' } }),
      field({ label: 'Quantity', name: 'quantity', type: 'number', value: editing ? String(editing.quantity) : '', attrs: { step: '1', min: '0' } }),
      field({ label: 'Category', name: 'category', value: editing?.category ?? '' }),
      formAlert(),
      h('div', { class: 'btn-row' }, submit, isEdit ? cancel : null));

    bindForm(form, submit, async (values) => {
      const body = {
        name: values.name,
        description: values.description,
        price: values.price === '' ? null : Number(values.price),
        quantity: values.quantity === '' ? null : Number(values.quantity),
        category: values.category,
      };
      if (isEdit) {
        await api(`/api/products/${editing.id}`, { method: 'PUT', body });
        toast('Product updated');
      } else {
        await api('/api/products', { method: 'POST', body });
        toast('Product added');
      }
      editing = null;
      renderForm();
      load();
    });

    formCard.replaceChildren(h('h2', { id: 'product-form-title' }, isEdit ? 'Edit product' : 'Add a product'), form);
  }

  page(
    h('h1', { tabindex: '-1' }, 'Products'),
    h('div', { class: 'split' },
      h('section', { class: 'card', 'aria-label': 'Product list' }, filters, results),
      formCard));
  renderForm();
  load();
}

/* ------------------------------------------------------------------ router */

const ROUTES = {
  '/login': { view: loginView, title: 'Sign in', public: true },
  '/signup': { view: signupView, title: 'Create account', public: true },
  '/verify': { view: verifyView, title: 'Verify account', public: true },
  '/dashboard': { view: dashboardView, title: 'Dashboard' },
  '/products': { view: productsView, title: 'Products' },
  '/settings': { view: settingsView, title: 'Settings' },
};

function currentPath() {
  return (location.hash.slice(1) || '/login').split('?')[0];
}

function renderNav() {
  const user = session.user;
  const signedIn = Boolean(session.token && user);
  $topbar.hidden = !signedIn;
  $nav.replaceChildren();
  if (!signedIn) return;
  const current = currentPath();
  const link = (path, label) => h('a', { class: 'nav-link', href: `#${path}`, 'aria-current': current === path ? 'page' : null }, label);
  $nav.append(...[
    link('/dashboard', 'Dashboard'),
    link('/products', 'Products'),
    user.userType === 'Administrator' ? link('/settings', 'Settings') : null,
    h('span', { class: 'who' }, user.username),
    h('button', { class: 'btn btn-quiet', type: 'button', onclick: logout }, 'Sign out'),
  ].filter(Boolean)); // Node.append(null) would print the text "null"
}

function route() {
  if (!location.hash) history.replaceState(null, '', '#/login');
  const path = currentPath();
  const entry = ROUTES[path];
  const signedIn = Boolean(session.token && session.user);

  if (!entry) { go(signedIn ? '/dashboard' : '/login'); return; }
  if (!entry.public && !signedIn) { go('/login'); return; }
  if (entry.public && signedIn) { go('/dashboard'); return; }

  document.title = `${entry.title} - Stockroom`;
  renderNav();
  entry.view();
  $app.querySelector('h1')?.focus({ preventScroll: true });
  window.scrollTo(0, 0);
}

window.addEventListener('hashchange', route);
route();
