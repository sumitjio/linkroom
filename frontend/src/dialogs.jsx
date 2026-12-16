import React, { useEffect, useRef, useState } from 'react';
import { ArrowUpRight, Copy, Download, Link2, Pencil, X } from 'lucide-react';
import QRCode from 'qrcode';
import { api, shortUrl } from './api';
import Chart from './Chart';
import { Status } from './ui';

function Dialog({ title, close, children, wide = false }) {
  const ref = useRef(null);
  useEffect(() => {
    const element = ref.current;
    element.showModal();
    return () => element.close();
  }, []);
  return <dialog ref={ref} className={'dialog surface' + (wide ? ' wide' : '')} aria-labelledby="dialog-title"
    onCancel={(event) => { event.preventDefault(); close(); }} onClick={(event) => { if (event.target === event.currentTarget) close(); }}>
    <div className="dialog-content">
      <div className="dialog-header"><h2 id="dialog-title">{title}</h2>
        <button className="icon-button" onClick={close} aria-label="Close dialog"><X size={20} /></button></div>
      {children}
    </div>
  </dialog>;
}

function expirationValue(value) {
  if (!value) return '';
  const time = new Date(value);
  return new Date(time.getTime() - time.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
}

export function LinkForm({ link, onClose, onSave }) {
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const initialExpiration = expirationValue(link?.expiresAt);
  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    setError('');
    try {
      const fields = Object.fromEntries(new FormData(event.currentTarget));
      const expiresAt = fields.expiration ? new Date(fields.expiration).toISOString() : null;
      const body = link
        ? { title: fields.title, enabled: link.enabled, expiresAt, changeExpiration: fields.expiration !== initialExpiration }
        : { title: fields.title, destination: fields.destination, code: fields.code, expiresAt };
      const result = await api(link ? '/links/' + link.code : '/links', { method: link ? 'PATCH' : 'POST', body });
      onSave(result);
    } catch (failure) { setError(failure.message); }
    finally { setBusy(false); }
  }

  return <Dialog title={link ? 'Edit link' : 'Create a short link'} close={onClose}>
    <form className="link-form" onSubmit={submit}>
      {!link && <label>Destination URL<input type="url" name="destination" required autoFocus maxLength={2048} placeholder="https://example.com/your-page" /></label>}
      <label>Link title <span>Optional</span><input name="title" maxLength={100} defaultValue={link?.title} placeholder="e.g. Design system" /></label>
      {!link && <label>Custom alias <span>Optional</span><div className="prefix-input"><span>/r/</span>
        <input name="code" pattern="[a-zA-Z0-9][a-zA-Z0-9\-]{1,30}[a-zA-Z0-9]" maxLength={32} placeholder="design-kit" /></div>
        <small>Use 3–32 letters or numbers, with hyphens between them.</small>
      </label>}
      <label>Expiration <span>Optional · local time</span><input name="expiration" type="datetime-local" defaultValue={initialExpiration} /></label>
      {error && <p className="error-text" role="alert">{error}</p>}
      <div className="dialog-actions"><button type="button" onClick={onClose} className="button secondary">Cancel</button>
        <button className="button primary" disabled={busy}><Link2 size={17} /> {busy ? 'Saving…' : link ? 'Save changes' : 'Create link'}</button></div>
    </form>
  </Dialog>;
}

export function LinkDetail({ link, focus, onClose, onEdit, onChange }) {
  const [current, setCurrent] = useState(link);
  const [data, setData] = useState(null);
  const [days, setDays] = useState(7);
  const [qr, setQr] = useState('');
  const [qrError, setQrError] = useState(false);
  const [tab, setTab] = useState(focus === 'qr' ? 'qr' : 'analytics');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [copyFeedback, setCopyFeedback] = useState('');
  const urlField = useRef(null);
  const url = shortUrl(link.code);

  useEffect(() => {
    let mounted = true;
    QRCode.toDataURL(url, { width: 320, margin: 2 })
      .then((image) => { if (mounted) setQr(image); })
      .catch(() => { if (mounted) setQrError(true); });
    return () => { mounted = false; };
  }, [url]);

  useEffect(() => {
    const controller = new AbortController();
    setData(null);
    setError('');
    api('/links/' + link.code + '/analytics?days=' + days, { signal: controller.signal })
      .then((result) => {
        if (controller.signal.aborted) return;
        setData(result);
        setCurrent(result.link);
      }).catch((failure) => { if (!controller.signal.aborted) setError(failure.message); });
    return () => controller.abort();
  }, [link.code, days]);

  async function toggle() {
    setBusy(true);
    setError('');
    try {
      const result = await api('/links/' + link.code, { method: 'PATCH', body: { enabled: !current.enabled } });
      setCurrent(result);
      onChange();
    } catch (failure) { setError(failure.message); }
    finally { setBusy(false); }
  }

  async function copy() {
    try {
      await navigator.clipboard.writeText(url);
      setCopyFeedback('Short link copied.');
    } catch {
      urlField.current.select();
      setCopyFeedback('Short URL selected for copying.');
    }
  }

  return <Dialog title={current.title} close={onClose} wide>
    <div className="detail-meta"><Status status={current.status} /><span>{current.expiresAt
      ? 'Expires ' + new Date(current.expiresAt).toLocaleString() : 'No expiration'}</span>
      {current.status !== 'blocked' && <button className="button secondary small" disabled={busy} onClick={() => onEdit(current)}><Pencil size={14} /> Edit</button>}
      {current.status !== 'expired' && current.status !== 'blocked' && <button className="button secondary small" disabled={busy || !data}
        onClick={toggle}>{current.enabled ? 'Pause' : 'Resume'}</button>}
    </div>
    <a className="destination" href={current.destination} target="_blank" rel="noreferrer">{current.destination} <ArrowUpRight size={14} /></a>
    <div className="short-field"><input ref={urlField} aria-label="Short URL" readOnly value={url} onFocus={(event) => event.target.select()} /><button className="button primary small"
      onClick={copy}><Copy size={15} /> Copy</button></div>
    {copyFeedback && <p className="copy-feedback" role="status">{copyFeedback}</p>}
    {error && <p className="error-text" role="alert">{error}</p>}
    <div className="detail-tabs" aria-label="Link details">
      <button aria-pressed={tab === 'analytics'} onClick={() => setTab('analytics')}>Analytics</button>
      <button aria-pressed={tab === 'qr'} onClick={() => setTab('qr')}>QR code</button>
    </div>
    {tab === 'analytics' && (data ? <Chart title="Link activity" series={data.series} days={days} setDays={setDays} total={data.periodClicks} />
      : !error && <p role="status" className="muted">Loading click activity…</p>)}
    {tab === 'qr' && <div className="qr-panel">{qr ? <><img src={qr} alt={'QR code for ' + current.title} width={160} height={160} />
      <a className="button secondary" download={link.code + '.png'} href={qr}><Download size={16} /> Download PNG</a></>
      : <p role="status">{qrError ? 'The QR code could not be generated.' : 'Generating QR code…'}</p>}</div>}
  </Dialog>;
}
