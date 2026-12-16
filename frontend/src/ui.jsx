import React from 'react';
import { Link2 } from 'lucide-react';

export function Brand() {
  return <div className="brand"><span className="brand-icon"><Link2 size={22} /></span><span>linkloom<span className="brand-dot">.</span></span></div>;
}

export function Status({ status }) {
  return <span className={'pill ' + status}><i />{status}</span>;
}
