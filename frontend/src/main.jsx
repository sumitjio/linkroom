import React, { useEffect, useState } from 'react';
import { createRoot } from 'react-dom/client';
import { ArrowRight, ArrowUpRight, BarChart3, Link2, ShieldCheck } from 'lucide-react';
import { api } from './api';
import Workspace from './Workspace';
import { Brand } from './ui';
import './styles.css';

function Auth({ session, onSession }) {
  const [register, setRegister] = useState(false);
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');

  async function signIn(event, demo = false) {
    event?.preventDefault();
    const fields = demo ? { email: 'demo@linkloom.local', password: 'linkloom-demo-2026' }
      : Object.fromEntries(new FormData(event.currentTarget));
    setError('');
    setBusy(demo ? 'demo' : 'form');
    try {
      if (register && !demo) await api('/register', { method: 'POST', body: fields });
      await api('/login', { method: 'POST', form: { email: fields.email, password: fields.password } });
      onSession(await api('/session'));
    } catch (failure) {
      setError(failure.status === 401 ? 'That email and password did not match.' : failure.message);
    } finally {
      setBusy('');
    }
  }

  return <div className="auth-page">
    <header className="auth-top"><Brand /></header>
    <main className="auth-layout">
      <section className="auth-hero">
        <h1>Short links.<br /><em>Clear insights.</em></h1>
        <p>Create memorable links, manage every destination, and see which links your audience opens.</p>
        <div className="hero-sample" aria-hidden="true">
          <div className="sample-top"><div className="metric-icon mint"><Link2 size={20} /></div><div><strong>Design system</strong><span>linkloom / design-kit</span></div><ArrowUpRight size={20} /></div>
          <div className="sample-stats"><div><span>CLICKS THIS WEEK</span><strong>1,287</strong></div><div className="sample-bars">{[30, 48, 39, 67, 53, 83, 72].map((height, index) => <i key={index} style={{ height: height + '%' }} />)}</div></div>
        </div>
        <div className="hero-features"><span><BarChart3 size={16} /> Click analytics</span><span><ShieldCheck size={16} /> Private workspaces</span></div>
      </section>
      <section className="auth-card surface">
        <h2>{register ? 'Create your workspace' : 'Welcome back'}</h2>
        <p>{register ? 'Start creating and tracking your short links.' : 'Sign in to manage your links.'}</p>
        <form onSubmit={signIn}>
          {register && <label>Name<input name="name" autoComplete="name" placeholder="Alex Morgan" maxLength={60} required /></label>}
          <label>Email<input name="email" autoComplete="email" type="email" placeholder="you@example.com" maxLength={254} required /></label>
          <label>Password<input name="password" type="password" autoComplete={register ? 'new-password' : 'current-password'}
            placeholder={register ? 'At least 10 characters' : 'Enter your password'} minLength={register ? 10 : 1} maxLength={72} required /></label>
          {register && session.inviteRequired && <label>Invite code<input name="inviteCode" type="password"
            autoComplete="off" placeholder="Enter your invite code" maxLength={128} required /></label>}
          {error && <p className="error-text" role="alert">{error}</p>}
          <button className="button primary auth-submit" disabled={!!busy}>{busy === 'form' ? 'Please wait…' : register ? 'Create account' : 'Sign in'} <ArrowRight size={17} /></button>
        </form>
        {session.demoEnabled && <button type="button" className="button secondary auth-demo" disabled={!!busy} onClick={() => signIn(null, true)}>{busy === 'demo' ? 'Opening demo…' : 'Explore demo workspace'} <ArrowUpRight size={16} /></button>}
        <div className="auth-switch">{register ? 'Already have an account?' : 'New to Linkloom?'} <button type="button" className="text-button"
          disabled={!!busy} onClick={() => { setError(''); setRegister(!register); }}>{register ? 'Sign in' : 'Create an account'}</button></div>
      </section>
    </main>
  </div>;
}

function App() {
  const [session, setSession] = useState(null);
  const [error, setError] = useState('');
  async function loadSession() {
    setError('');
    try { setSession(await api('/session')); }
    catch { setError('Linkloom could not connect to the server.'); }
  }
  useEffect(() => { loadSession(); }, []);
  if (!session) return <main className="loading-screen"><Brand /><p role={error ? 'alert' : 'status'}>{error || 'Loading Linkloom…'}</p>
    {error && <button className="button secondary" onClick={loadSession}>Retry</button>}</main>;
  return session.user
    ? <Workspace user={session.user} refreshSession={loadSession} />
    : <Auth session={session} onSession={setSession} />;
}

createRoot(document.getElementById('root')).render(<App />);
