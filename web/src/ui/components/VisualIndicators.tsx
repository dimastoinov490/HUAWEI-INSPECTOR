import React, { useState } from 'react';
import { Radio } from 'lucide-react';
import { type DailyTrafficEntry, type SpeedSample } from '../../core/models/diagnosticModels';
import { NetworkUtils } from '../../core/utils/NetworkUtils';
import { BrandColors, type ThemePalette } from '../theme/palette';
import { useThemeClass } from './InspectorUI';

export function computeSignalColor(rssiDbm?: number | null, signalBars?: number | null): string {
  if (rssiDbm != null) {
    if (rssiDbm >= -75) return BrandColors.success;
    if (rssiDbm >= -92) return BrandColors.warning;
    return BrandColors.error;
  }
  if (signalBars != null) {
    if (signalBars >= 4) return BrandColors.success;
    if (signalBars >= 2) return BrandColors.warning;
    return BrandColors.error;
  }
  return '#6278A0';
}

export const HuaweiFanEmblem: React.FC<{ size?: number }> = ({ size = 28 }) => (
  <svg width={size} height={size} viewBox="0 0 36 36" fill="none" aria-hidden="true">
    <defs>
      <linearGradient id="huaweiPetal" x1="0" y1="0" x2="1" y2="1">
        <stop offset="0%" stopColor={BrandColors.coralEmblem} />
        <stop offset="100%" stopColor={BrandColors.redEmblem} />
      </linearGradient>
    </defs>
    {[-62, -37, -12, 12, 37, 62].map((angle) => (
      <ellipse
        key={angle}
        cx="18"
        cy="10"
        rx="2.3"
        ry="7.5"
        fill="url(#huaweiPetal)"
        transform={`rotate(${angle} 18 24)`}
      />
    ))}
    <rect x="13" y="25" width="10" height="2" rx="1" fill="url(#huaweiPetal)" />
  </svg>
);

interface RouterHeroVisualProps {
  isConnected: boolean;
  accentColor: string;
  size?: number;
}

export const RouterHeroVisual: React.FC<RouterHeroVisualProps> = ({
  isConnected,
  accentColor,
  size = 112,
}) => {
  const [imgError, setImgError] = useState(false);

  return (
    <div
      className="relative flex items-center justify-center shrink-0"
      style={{ width: size, height: size }}
    >
      <div
        className="absolute inset-1 rounded-full blur-xl opacity-45"
        style={{ backgroundColor: accentColor }}
      />
      <div
        className="relative w-full h-full rounded-[22px] border overflow-hidden flex items-center justify-center bg-[#0D1535]"
        style={{
          borderColor: isConnected ? `${accentColor}88` : '#283768',
          boxShadow: `0 10px 28px ${accentColor}30`,
        }}
      >
        {!imgError ? (
          <img
            src="/images/router_icon.jpg"
            alt="Huawei E5576-322"
            className="w-full h-full object-cover"
            onError={() => setImgError(true)}
          />
        ) : (
          <div className="flex flex-col items-center justify-center gap-1.5 text-center p-2">
            <Radio className="w-8 h-8" style={{ color: accentColor }} />
            <span className="font-mono-code text-[10px] font-bold text-white">E5576-322</span>
          </div>
        )}
      </div>
    </div>
  );
};

interface SignalBarsIndicatorProps {
  bars?: number | null;
  maxBars?: number;
  activeColor?: string;
}

export const SignalBarsIndicator: React.FC<SignalBarsIndicatorProps> = ({
  bars = 0,
  maxBars = 5,
  activeColor = BrandColors.cyan,
}) => {
  const count = Math.max(0, Math.min(maxBars, bars ?? 0));
  return (
    <div className="inline-flex items-end gap-1 h-6" aria-label={`Сигнал ${count} из ${maxBars}`}>
      {Array.from({ length: maxBars }).map((_, i) => {
        const active = i < count;
        const heightPct = ((i + 1) / maxBars) * 100;
        return (
          <span
            key={i}
            className="w-1.5 rounded-t transition-colors"
            style={{
              height: `${heightPct}%`,
              backgroundColor: active ? activeColor : '#283768',
            }}
          />
        );
      })}
    </div>
  );
};

interface CircularSignalGaugeProps {
  rssiDbm?: number | null;
  signalBars?: number | null;
  maxBars?: number;
  label?: string;
}

export const CircularSignalGauge: React.FC<CircularSignalGaugeProps> = ({
  rssiDbm,
  signalBars,
  maxBars = 5,
  label = 'RSSI',
}) => {
  const color = computeSignalColor(rssiDbm, signalBars);
  let fraction = 0;
  if (rssiDbm != null) {
    fraction = Math.max(0.08, Math.min(1, (rssiDbm + 113) / 62));
  } else if (signalBars != null && maxBars > 0) {
    fraction = Math.max(0, Math.min(1, signalBars / maxBars));
  }
  const r = 42;
  const c = 2 * Math.PI * r;
  const sweep = c * 0.75;
  const filled = sweep * fraction;

  return (
    <div className="relative w-28 h-28 flex items-center justify-center shrink-0">
      <svg className="w-full h-full -rotate-[225deg]" viewBox="0 0 100 100">
        <circle
          cx="50"
          cy="50"
          r={r}
          fill="none"
          stroke="#1F2D5C"
          strokeWidth="8"
          strokeLinecap="round"
          strokeDasharray={`${sweep} ${c}`}
        />
        <circle
          cx="50"
          cy="50"
          r={r}
          fill="none"
          stroke={color}
          strokeWidth="8"
          strokeLinecap="round"
          strokeDasharray={`${filled} ${c}`}
        />
      </svg>
      <div className="absolute inset-0 flex flex-col items-center justify-center text-center">
        <span className="font-mono-code text-base font-bold text-white leading-none">
          {rssiDbm != null ? `${rssiDbm}` : signalBars != null ? `${signalBars}/${maxBars}` : '—'}
        </span>
        <span className="text-[10px] text-[#98ACD0] mt-1">{rssiDbm != null ? 'дБм' : label}</span>
      </div>
    </div>
  );
};

interface DualTrafficWaveChartProps {
  samples: SpeedSample[];
  palette: ThemePalette;
}

export const DualTrafficWaveChart: React.FC<DualTrafficWaveChartProps> = ({ samples, palette }) => {
  const cls = useThemeClass(palette);
  if (samples.length < 2) {
    return (
      <div className={`h-32 rounded-2xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} flex items-center justify-center text-xs text-[#98ACD0] px-4 text-center`}>
        Накопится после двух опросов роутера
      </div>
    );
  }

  const maxSpeed = Math.max(
    1024,
    ...samples.map((s) => Math.max(s.downloadBytesPerSec, s.uploadBytesPerSec))
  );
  const w = 320;
  const h = 110;
  const toPoints = (vals: number[]) =>
    vals.map((v, idx) => {
      const x = (idx / Math.max(1, vals.length - 1)) * w;
      const y = h - 8 - (v / maxSpeed) * (h - 20);
      return `${x.toFixed(1)},${y.toFixed(1)}`;
    });

  const dlPts = toPoints(samples.map((s) => s.downloadBytesPerSec));
  const ulPts = toPoints(samples.map((s) => s.uploadBytesPerSec));
  const dlLine = dlPts.join(' ');
  const ulLine = ulPts.join(' ');
  const dlArea = `0,${h} ${dlLine} ${w},${h}`;

  return (
    <div className={`rounded-2xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} p-3`}>
      <svg viewBox={`0 0 ${w} ${h}`} className="w-full h-28 overflow-visible">
        <defs>
          <linearGradient id="dlAreaGrad" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor={BrandColors.cyan} stopOpacity="0.35" />
            <stop offset="100%" stopColor={BrandColors.cyan} stopOpacity="0.02" />
          </linearGradient>
        </defs>
        {[0.25, 0.5, 0.75].map((f) => (
          <line key={f} x1="0" y1={h * f} x2={w} y2={h * f} stroke="rgba(255,255,255,0.08)" strokeWidth="1" />
        ))}
        <polygon points={dlArea} fill="url(#dlAreaGrad)" />
        <polyline fill="none" stroke={BrandColors.cyan} strokeWidth="2.5" strokeLinejoin="round" points={dlLine} />
        <polyline fill="none" stroke={BrandColors.purple} strokeWidth="2" strokeLinejoin="round" points={ulLine} />
      </svg>
      <div className="flex items-center justify-between text-[11px] text-[#98ACD0] mt-1">
        <div className="flex items-center gap-3">
          <span className="inline-flex items-center gap-1.5">
            <span className="w-2.5 h-2.5 rounded-full bg-[#22D3EE]" /> Входящий
          </span>
          <span className="inline-flex items-center gap-1.5">
            <span className="w-2.5 h-2.5 rounded-full bg-[#7C3AED]" /> Исходящий
          </span>
        </div>
        <span className="font-mono-code">Пик: {NetworkUtils.formatSpeed(maxSpeed)}</span>
      </div>
    </div>
  );
};

interface DailyTrafficBarChartProps {
  entries: DailyTrafficEntry[];
  palette: ThemePalette;
}

export const DailyTrafficBarChart: React.FC<DailyTrafficBarChartProps> = ({ entries, palette }) => {
  const cls = useThemeClass(palette);
  if (entries.length === 0) {
    return (
      <div className={`h-24 rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} flex items-center justify-center text-xs text-[#98ACD0]`}>
        Дневная история недоступна
      </div>
    );
  }
  const maxVal = Math.max(1, ...entries.map((e) => e.downloadBytes + e.uploadBytes));
  return (
    <div className="flex items-end gap-1.5 h-32 pt-2">
      {entries.slice(-14).map((e, i) => {
        const total = e.downloadBytes + e.uploadBytes;
        const pct = Math.max(6, Math.round((total / maxVal) * 100));
        return (
          <div key={`${e.dateLabel}-${i}`} className="flex-1 flex flex-col items-center gap-1 h-full justify-end">
            <div
              className="w-full rounded-t-md bg-gradient-to-t from-[#3B82F6] to-[#22D3EE]"
              style={{ height: `${pct}%` }}
              title={`${e.dateLabel}: ${NetworkUtils.formatBytes(total)}`}
            />
            <span className="text-[9px] font-mono-code text-[#6278A0] truncate max-w-full">
              {e.dateLabel.slice(-5)}
            </span>
          </div>
        );
      })}
    </div>
  );
};

interface TrafficDonutChartProps {
  downloadBytes: number;
  uploadBytes: number;
}

export const TrafficDonutChart: React.FC<TrafficDonutChartProps> = ({ downloadBytes, uploadBytes }) => {
  const total = Math.max(1, downloadBytes + uploadBytes);
  const dlRatio = downloadBytes / total;
  const r = 38;
  const c = 2 * Math.PI * r;
  const dlArc = c * dlRatio;

  return (
    <div className="flex items-center gap-4">
      <div className="relative w-24 h-24 shrink-0 flex items-center justify-center">
        <svg className="w-full h-full -rotate-90" viewBox="0 0 100 100">
          <circle cx="50" cy="50" r={r} fill="none" stroke={BrandColors.purple} strokeWidth="12" />
          <circle
            cx="50"
            cy="50"
            r={r}
            fill="none"
            stroke={BrandColors.cyan}
            strokeWidth="12"
            strokeDasharray={`${dlArc} ${c}`}
          />
        </svg>
        <div className="absolute text-center">
          <span className="text-[10px] font-mono-code font-bold text-white">
            {Math.round(dlRatio * 100)}%
          </span>
        </div>
      </div>
      <div className="space-y-2 text-xs">
        <div className="flex items-center gap-2">
          <span className="w-2.5 h-2.5 rounded-full bg-[#22D3EE]" />
          <span className="text-[#98ACD0]">Приём:</span>
          <span className="font-mono-code font-semibold text-white">{NetworkUtils.formatBytes(downloadBytes)}</span>
        </div>
        <div className="flex items-center gap-2">
          <span className="w-2.5 h-2.5 rounded-full bg-[#7C3AED]" />
          <span className="text-[#98ACD0]">Передача:</span>
          <span className="font-mono-code font-semibold text-white">{NetworkUtils.formatBytes(uploadBytes)}</span>
        </div>
      </div>
    </div>
  );
};
