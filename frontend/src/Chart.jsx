import React from 'react';
import { BarChart3, ChevronDown } from 'lucide-react';
import { count, dateLabel } from './api';

export default function Chart({ series, days, setDays, title = 'Click activity', total }) {
  const maximum = Math.max(0, ...series.map((day) => day.clicks));
  const step = Math.max(1, Math.ceil(maximum / 4));
  const ceiling = step * 4;
  const axis = [4, 3, 2, 1, 0].map((value) => value * step);

  return <section className="surface chart-card">
    <div className="section-header">
      <div><h2>{title}</h2><p>Daily redirects · UTC</p></div>
      <label className="select-wrap"><span className="visually-hidden">Analytics period</span>
        <select value={days} onChange={(event) => setDays(Number(event.target.value))}>
          <option value={7}>Last 7 days</option><option value={30}>Last 30 days</option>
        </select><ChevronDown size={15} />
      </label>
    </div>
    <div className="chart-total"><strong>{count(total)}</strong><span>clicks in this period</span></div>
    {maximum ? <div className={'plot ' + (days === 30 ? 'plot-dense' : '')} role="group" aria-label="Daily click totals">
      <div className="chart-scale" aria-hidden="true">{axis.map((value) => <span key={value}>{count(value)}</span>)}</div>
      <div className="chart-lines" aria-hidden="true">{axis.map((value) => <i key={value} />)}</div>
      <div className="chart-bars" style={{ '--days': series.length }}>{series.map((day, index) => {
        const label = dateLabel(day.date, { month: 'short', day: 'numeric' });
        const showLabel = days === 7 || index % 7 === 0 || index === series.length - 1;
        return <div className="chart-column" key={day.date}>
          <div className="chart-track"><div className="chart-bar" tabIndex={0}
            style={{ '--bar-height': (day.clicks / ceiling * 100) + '%' }}
            aria-label={label + ', ' + count(day.clicks) + ' clicks'}>
            <span className="chart-tip" aria-hidden="true">{label} · {count(day.clicks)}</span>
          </div></div>
          <span className={'chart-label ' + (index === series.length - 1 ? 'last-label' : '')} aria-hidden="true">{showLabel ? label : ''}</span>
        </div>;
      })}</div>
    </div> : <div className="chart-empty"><BarChart3 size={26} /><strong>No redirects in this period</strong><span>Activity appears when someone opens a short link.</span></div>}
  </section>;
}
