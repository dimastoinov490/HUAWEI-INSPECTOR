import React from 'react';
import { type SignalMetric, type SignalSample, signalMetricValueOf as signalMetricValue } from '../../core/monitor/MonitorModels';
import { type TrafficSample } from '../../core/monitor/TrafficMonitor';
import { BrandColors, type ThemePalette } from '../theme/palette';
import { useThemeClass } from './InspectorUI';

export function chartRangeLabel(firstMillis: number, lastMillis: number): string {
  const fmt = (ms: number) =>
    new Date(ms).toLocaleTimeString('ru-RU', { hour: '2-digit', minute: '2-digit' });
  return `${fmt(firstMillis)} — ${fmt(lastMillis)}`;
}

interface SignalHistoryChartProps {
  samples: SignalSample[];
  metric: SignalMetric;
  color?: string;
  palette: ThemePalette;
}

export const SignalHistoryChart: React.FC<SignalHistoryChartProps> = ({
  samples,
  metric,
  color = BrandColors.cyan,
  palette,
}) => {
  const cls = useThemeClass(palette);
  const points = samples
    .map((s) => {
      const val = signalMetricValue(metric, s);
      return val != null ? { t: s.timestampMillis, v: val } : null;
    })
    .filter((x): x is { t: number; v: number } => x !== null);

  if (points.length < 2) {
    return (
      <div className={`h-36 rounded-2xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} flex items-center justify-center text-xs text-[#98ACD0] px-4 text-center`}>
        Нет данных для графика. Нужны минимум два измерения.
      </div>
    );
  }

  const minV = Math.min(...points.map((p) => p.v));
  const maxV = Math.max(...points.map((p) => p.v));
  const spanV = maxV - minV > 0 ? maxV - minV : 1;
  const minT = points[0].t;
  const maxT = points[points.length - 1].t;
  const spanT = maxT - minT > 0 ? maxT - minT : 1;

  const w = 360;
  const h = 130;
  const coords = points.map((p) => ({
    x: ((p.t - minT) / spanT) * (w - 16) + 8,
    y: h - 10 - ((p.v - minV) / spanV) * (h - 22),
  }));
  const poly = coords.map((c) => `${c.x.toFixed(1)},${c.y.toFixed(1)}`).join(' ');

  return (
    <div className={`rounded-2xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} p-3`}>
      <svg viewBox={`0 0 ${w} ${h}`} className="w-full h-36">
        {[0.25, 0.5, 0.75].map((f) => (
          <line key={f} x1="0" y1={h * f} x2={w} y2={h * f} stroke="rgba(255,255,255,0.08)" strokeWidth="1" />
        ))}
        <polyline fill="none" stroke={color} strokeWidth="2.2" strokeLinejoin="round" points={poly} />
        {coords.map((c, idx) => (
          <circle key={idx} cx={c.x} cy={c.y} r="2.5" fill={color} />
        ))}
      </svg>
      <div className="flex items-center justify-between text-[11px] font-mono-code text-[#98ACD0] mt-1">
        <span>min: {minV.toFixed(1)}</span>
        <span>{chartRangeLabel(minT, maxT)}</span>
        <span>max: {maxV.toFixed(1)}</span>
      </div>
    </div>
  );
};

interface TrafficHistoryChartProps {
  samples: TrafficSample[];
  palette: ThemePalette;
}

export const TrafficHistoryChart: React.FC<TrafficHistoryChartProps> = ({ samples, palette }) => {
  const cls = useThemeClass(palette);
  const dl = samples
    .map((s) => (s.derivedDownloadRate != null ? { t: s.timestampMillis, v: s.derivedDownloadRate } : null))
    .filter((x): x is { t: number; v: number } => x !== null);
  const ul = samples
    .map((s) => (s.derivedUploadRate != null ? { t: s.timestampMillis, v: s.derivedUploadRate } : null))
    .filter((x): x is { t: number; v: number } => x !== null);
  const all = [...dl, ...ul];

  if (all.length < 2) {
    return (
      <div className={`h-36 rounded-2xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} flex items-center justify-center text-xs text-[#98ACD0] px-4 text-center`}>
        Нет данных для графика. Нужны минимум два измерения.
      </div>
    );
  }

  const minT = Math.min(...all.map((p) => p.t));
  const maxT = Math.max(...all.map((p) => p.t));
  const spanT = maxT - minT > 0 ? maxT - minT : 1;
  const maxRate = Math.max(1, ...all.map((p) => p.v));

  const w = 360;
  const h = 130;
  const toLine = (series: Array<{ t: number; v: number }>) =>
    series
      .map((p) => {
        const x = ((p.t - minT) / spanT) * (w - 16) + 8;
        const y = h - 10 - (p.v / maxRate) * (h - 22);
        return `${x.toFixed(1)},${y.toFixed(1)}`;
      })
      .join(' ');

  return (
    <div className={`rounded-2xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} p-3`}>
      <svg viewBox={`0 0 ${w} ${h}`} className="w-full h-36">
        {[0.25, 0.5, 0.75].map((f) => (
          <line key={f} x1="0" y1={h * f} x2={w} y2={h * f} stroke="rgba(255,255,255,0.08)" strokeWidth="1" />
        ))}
        {dl.length >= 2 && (
          <polyline fill="none" stroke={BrandColors.cyan} strokeWidth="2.2" points={toLine(dl)} />
        )}
        {ul.length >= 2 && (
          <polyline fill="none" stroke={BrandColors.purple} strokeWidth="2" points={toLine(ul)} />
        )}
      </svg>
      <div className="flex items-center justify-between text-[11px] text-[#98ACD0] mt-1">
        <div className="flex items-center gap-3">
          <span className="inline-flex items-center gap-1.5">
            <span className="w-2.5 h-2.5 rounded-full bg-[#22D3EE]" /> Приём
          </span>
          <span className="inline-flex items-center gap-1.5">
            <span className="w-2.5 h-2.5 rounded-full bg-[#7C3AED]" /> Отдача
          </span>
        </div>
        <span className="font-mono-code">{chartRangeLabel(minT, maxT)}</span>
      </div>
    </div>
  );
};
