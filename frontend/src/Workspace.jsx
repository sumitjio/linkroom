import React, { useEffect, useState } from 'react';
import { Activity, ArrowDownLeft, ArrowUpRight, ChevronDown, ChevronLeft, ChevronRight, Copy,
  LayoutGrid, Link2, List, LogOut, MousePointer2, Plus, QrCode, Search, SlidersHorizontal } from 'lucide-react';
import { api, count, dateLabel, shortUrl } from './api';
import { Brand, Status } from './ui';
import Chart from './Chart';
import { LinkDetail, LinkForm } from './dialogs';

const FILTERS = [['all', 'All statuses'], ['active', 'Active'], ['paused', 'Paused'], ['expired', 'Expired'], ['blocked', 'Blocked']];

function StatCard({ icon: Icon, theme, label, value, hint }) {
  return <article className="surface stat-card">
    <div><p>{label}</p><strong>{count(value)}</strong><small>{hint}</small></div>
    <span className={'metric-icon ' + theme}><Icon size={19} /></span>
  </article>;
}

function LinksTable({ data, open, copy, search, setSearch, status, setStatus, setPage, create }) {
  const pages = Math.max(1, Math.ceil(data.matchingLinks / data.pageSize));
  return <section className="surface links-card">
    <div className="section-header links-header">
      <div><h2>Your links</h2><p>Manage, share, and track your short links.</p></div>
      <div className="link-filters">
        <label className="search"><Search size={16} /><span className="visually-hidden">Search links</span>
          <input value={search} maxLength={150} placeholder="Search links…" onChange={(event) => setSearch(event.target.value)} />
        </label>
        <label className="select-wrap status-select"><SlidersHorizontal size={14} /><span className="visually-hidden">Filter by status</span>
          <select value={status} onChange={(event) => setStatus(event.target.value)}>
            {FILTERS.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
          </select><ChevronDown size={14} />
        </label>
      </div>
    </div>
    {data.links.length > 0 ? <div className="table-scroll">
      <table><thead><tr><th scope="col">Link</th><th scope="col">Status</th><th scope="col">Clicks</th><th scope="col">Created</th>
        <th scope="col"><span className="visually-hidden">Actions</span></th></tr></thead>
        <tbody>{data.links.map((link, index) => <tr key={link.code}>
          <td><div className="link-cell"><span className={'tile tile-' + (index % 4)}><Link2 size={17} /></span><div>
            <button type="button" className="link-name" onClick={() => open(link)}>{link.title}</button>
            <span className="alias">/r/{link.code}</span>
          </div></div></td>
          <td><Status status={link.status} /></td><td className="cell-count">{count(link.clicks)}</td>
          <td className="muted cell-date">{dateLabel(link.createdAt, { month: 'short', day: 'numeric', year: 'numeric' })}</td>
          <td><div className="row-actions">
            <button className="icon-button" title="Copy short link" aria-label={'Copy ' + link.title} onClick={() => copy(link)}><Copy size={16} /></button>
            <button className="icon-button" title="Analytics and QR code" aria-label={'Details for ' + link.title} onClick={() => open(link, 'qr')}><QrCode size={17} /></button>
            {link.status === 'active' && <a className="icon-button open-link" href={shortUrl(link.code)} target="_blank" rel="noreferrer"
              title="Open short link" aria-label={'Open ' + link.title}><ArrowUpRight size={17} /></a>}
          </div></td>
        </tr>)}</tbody>
      </table>
    </div> : <div className="empty-links"><Link2 size={28} /><strong>{search || status !== 'all' ? 'No matching links' : 'Create your first short link'}</strong>
      <span>{search || status !== 'all' ? 'Try another search or status filter.' : 'Add a destination and give it an alias you can share.'}</span>
      {!search && status === 'all' && <button className="button secondary" onClick={create}><Plus size={16} /> New link</button>}</div>}
    <footer className="table-footer">
      <span>{data.matchingLinks ? 'Showing ' + ((data.page - 1) * data.pageSize + 1) + '–' + Math.min(data.page * data.pageSize, data.matchingLinks)
        + ' of ' + count(data.matchingLinks) : '0 links'}</span>
      {pages > 1 && <div className="pagination"><button className="icon-button" aria-label="Previous page" disabled={data.page <= 1} onClick={() => setPage(data.page - 1)}><ChevronLeft size={16} /></button>
        <span>{data.page} / {pages}</span>
        <button className="icon-button" aria-label="Next page" disabled={data.page >= pages} onClick={() => setPage(data.page + 1)}><ChevronRight size={16} /></button></div>}
    </footer>
  </section>;
}

export default function Workspace({ user, refreshSession }) {
  const [view, setView] = useState('overview');
  const [search, setSearch] = useState('');
  const [status, setStatus] = useState('all');
  const [page, setPage] = useState(1);
  const [days, setDays] = useState(7);
  const [data, setData] = useState(null);
  const [error, setError] = useState('');
  const [pending, setPending] = useState(true);
  const [revision, setRevision] = useState(0);
  const [dialog, setDialog] = useState(null);
  const [notification, setNotification] = useState(null);

  useEffect(() => {
    const controller = new AbortController();
    setPending(true);
    setError('');
    const job = setTimeout(async () => {
      try {
        const parameters = new URLSearchParams({ q: search, status, page, days });
        const result = await api('/dashboard?' + parameters, { signal: controller.signal });
        setData(result);
      } catch (failure) {
        if (controller.signal.aborted) return;
        if (failure.status === 401) refreshSession();
        else setError(failure.message);
      } finally {
        if (!controller.signal.aborted) setPending(false);
      }
    }, 130);
    return () => { clearTimeout(job); controller.abort(); };
  }, [search, status, page, days, revision]);

  useEffect(() => {
    const refresh = () => setRevision((value) => value + 1);
    window.addEventListener('focus', refresh);
    return () => window.removeEventListener('focus', refresh);
  }, []);

  useEffect(() => {
    if (!notification) return;
    const timeout = setTimeout(() => setNotification(null), 3500);
    return () => clearTimeout(timeout);
  }, [notification]);

  const initials = user.name.split(/\s+/).slice(0, 2).map((part) => part[0]).join('').toUpperCase();
  const notify = (message) => setNotification({ message });
  const reload = () => setRevision((value) => value + 1);
  const create = () => setDialog({ kind: 'new' });
  const open = (link, focus) => setDialog({ kind: 'detail', link, focus });

  async function copy(link) {
    try {
      await navigator.clipboard.writeText(shortUrl(link.code));
      notify('Short link copied.');
    } catch {
      open(link);
      notify('Select the short URL to copy it manually.');
    }
  }

  async function logout() {
    try {
      await api('/logout', { method: 'POST' });
      await refreshSession();
    } catch (failure) { notify(failure.message); }
  }

  function saved(link, edited) {
    if (!edited) { setSearch(''); setStatus('all'); setPage(1); }
    open(link);
    reload();
    notify(edited ? 'Link updated.' : 'Short link created.');
  }

  return <div className="workspace">
    <a href="#workspace-content" className="skip-link">Skip to workspace</a>
    <aside className="sidebar">
      <Brand />
      <nav aria-label="Workspace">
        <div className="nav-heading">WORKSPACE</div>
        <button className={view === 'overview' ? 'selected' : ''} aria-current={view === 'overview' ? 'page' : undefined} onClick={() => setView('overview')}><LayoutGrid size={18} /> Overview</button>
        <button className={view === 'links' ? 'selected' : ''} aria-current={view === 'links' ? 'page' : undefined} onClick={() => setView('links')}><List size={19} /> Link library</button>
      </nav>
      <div className="profile">
        <div className="avatar">{initials}</div><div><strong>{user.name}</strong><span>{user.email}</span></div>
        <button className="icon-button" onClick={logout} aria-label="Sign out" title="Sign out"><LogOut size={17} /></button>
      </div>
    </aside>
    <div className="workspace-content">
      <header className="topbar"><span>Workspace <ChevronRight size={15} /> <strong>{view === 'overview' ? 'Overview' : 'Link library'}</strong></span>
        {user.email === 'demo@linkloom.local' && <span className="demo-label"><i /> Demo workspace</span>}
      </header>
      <main className="dashboard" id="workspace-content" tabIndex={-1}>
        <div className="page-title">
          <div><h1>{view === 'overview' ? 'Link overview' : 'Link library'}</h1>
            <p>{view === 'overview' ? 'A pulse check on every link you share.' : 'Find, share, and update links in your workspace.'}</p></div>
          <button className="button primary" onClick={create}><Plus size={18} /> New link</button>
        </div>
        {error && <div className="notice error-text" role="alert">{error} <button className="text-button" onClick={reload}>Retry</button></div>}
        {!data && !error && <div className="surface loading-card" role="status">Loading your workspace…</div>}
        {data && <div className="dashboard-panels" aria-busy={pending}>
          {view === 'overview' && <>
            <div className="metrics">
              <StatCard icon={Link2} theme="mint" label="Total links" value={data.stats.totalLinks} hint="In your workspace" />
              <StatCard icon={MousePointer2} theme="gold" label="Total clicks" value={data.stats.totalClicks} hint="Across all links · all time" />
              <StatCard icon={Activity} theme="lilac" label="Active links" value={data.stats.activeLinks} hint="Currently redirecting" />
            </div>
            <Chart series={data.series} days={days} setDays={setDays} total={data.stats.periodClicks} />
          </>}
          <LinksTable data={data} open={open} copy={copy} search={search} status={status} setPage={setPage}
            setSearch={(value) => { setSearch(value); setPage(1); }} setStatus={(value) => { setStatus(value); setPage(1); }} create={create} />
        </div>}
      </main>
    </div>
    {dialog?.kind === 'new' && <LinkForm key="new" onClose={() => setDialog(null)} onSave={(link) => saved(link, false)} />}
    {dialog?.kind === 'edit' && <LinkForm key="edit" link={dialog.link} onClose={() => open(dialog.link)} onSave={(link) => saved(link, true)} />}
    {dialog?.kind === 'detail' && <LinkDetail key={dialog.link.code + (dialog.focus ?? '')} link={dialog.link} focus={dialog.focus}
      onClose={() => setDialog(null)} onEdit={(link) => setDialog({ kind: 'edit', link })} onChange={reload} />}
    {notification && <div className="toast" role="status"><ArrowDownLeft size={17} />{notification.message}</div>}
  </div>;
}
