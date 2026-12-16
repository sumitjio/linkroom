let csrfToken;

export async function api(path, { method = 'GET', body, form, signal } = {}) {
  const headers = new Headers();
  if (method !== 'GET' && csrfToken) headers.set('X-CSRF-TOKEN', csrfToken);
  if (body) headers.set('Content-Type', 'application/json');
  if (form) headers.set('Content-Type', 'application/x-www-form-urlencoded');
  const response = await fetch('/api' + path, {
    method, headers, signal, credentials: 'same-origin',
    body: body ? JSON.stringify(body) : form ? new URLSearchParams(form) : undefined,
  });
  if (response.status === 204) return null;
  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    const fallback = { 400: 'Check the form and try again.', 401: 'Sign in to continue.',
      403: 'Your request could not be verified. Refresh the page and try again.' };
    const message = payload.detail === 'Invalid request content.' ? null : payload.detail;
    const error = new Error(message || fallback[response.status] || 'Something went wrong. Please try again.');
    error.status = response.status;
    throw error;
  }
  if (path === '/session') csrfToken = payload.csrfToken;
  return payload;
}

export const shortUrl = (code) => new URL('/r/' + encodeURIComponent(code), window.location.origin).href;
export const count = new Intl.NumberFormat('en').format;
export const dateLabel = (day, options) => new Intl.DateTimeFormat('en', { timeZone: 'UTC', ...options })
  .format(new Date(day));
