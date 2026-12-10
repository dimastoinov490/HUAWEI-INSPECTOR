import { MONITOR_PERIOD_META, type MonitorPeriod } from './MonitorModels';

export interface TrafficSample {
  timestampMillis: number;
  totalDownloadBytes?: number | null;
  totalUploadBytes?: number | null;
  derivedDownloadRate?: number | null;
  derivedUploadRate?: number | null;
  routerDownloadRate?: number | null;
  routerUploadRate?: number | null;
  connected?: boolean | null;
  counterReset?: boolean;
}

export interface TrafficCounters {
  downloadBytes?: number | null;
  uploadBytes?: number | null;
  routerDownloadRate?: number | null;
  routerUploadRate?: number | null;
  connected?: boolean | null;
}

export type TrafficStep =
  | { kind: 'stored'; sample: TrafficSample }
  | { kind: 'skipped'; reason: string };

export class TrafficHistoryAccumulator {
  static readonly DEFAULT_MAX_GAP_MILLIS = 10 * 60 * 1000;
  static readonly DEFAULT_MAX_RATE_BYTES_PER_SEC = 50 * 1024 * 1024;

  private readonly maxGapMillis: number;
  private readonly maxRateBytesPerSec: number;

  constructor(
    maxGapMillis = TrafficHistoryAccumulator.DEFAULT_MAX_GAP_MILLIS,
    maxRateBytesPerSec = TrafficHistoryAccumulator.DEFAULT_MAX_RATE_BYTES_PER_SEC
  ) {
    this.maxGapMillis = maxGapMillis;
    this.maxRateBytesPerSec = maxRateBytesPerSec;
  }

  next(previous: TrafficSample | undefined, nowMillis: number, counters: TrafficCounters): TrafficStep {
    if (counters.downloadBytes == null && counters.uploadBytes == null) {
      return { kind: 'skipped', reason: 'Счётчики трафика не пришли' };
    }
    if (previous && nowMillis <= previous.timestampMillis) {
      return { kind: 'skipped', reason: 'Время измерения не растёт' };
    }

    let reset = false;
    const elapsed = previous ? nowMillis - previous.timestampMillis : null;

    const rate = (current?: number | null, before?: number | null): number | null => {
      if (current == null || before == null) return null;
      if (current < before) {
        reset = true;
        return null;
      }
      if (elapsed == null || elapsed <= 0 || elapsed > this.maxGapMillis) return null;
      if (counters.connected === false) return null;
      const value = Math.floor(((current - before) * 1000) / elapsed);
      return value >= 0 && value <= this.maxRateBytesPerSec ? value : null;
    };

    const derivedDownloadRate = rate(counters.downloadBytes, previous?.totalDownloadBytes);
    const derivedUploadRate = rate(counters.uploadBytes, previous?.totalUploadBytes);

    return {
      kind: 'stored',
      sample: {
        timestampMillis: nowMillis,
        totalDownloadBytes: counters.downloadBytes ?? null,
        totalUploadBytes: counters.uploadBytes ?? null,
        derivedDownloadRate,
        derivedUploadRate,
        routerDownloadRate: counters.routerDownloadRate ?? null,
        routerUploadRate: counters.routerUploadRate ?? null,
        connected: counters.connected ?? null,
        counterReset: reset,
      },
    };
  }
}

export interface TrafficTotals {
  downloadBytes: number;
  uploadBytes: number;
  sampleCount: number;
}

export interface DailyTrafficTotal {
  dayKey: string;
  downloadBytes: number;
  uploadBytes: number;
}

function dayKey(millis: number): string {
  const d = new Date(millis);
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

function delta(before?: number | null, after?: number | null): number | null {
  if (before == null || after == null || after < before) return null;
  return after - before;
}

export const TrafficHistoryTools = {
  within(samples: TrafficSample[], period: MonitorPeriod, nowMillis: number): TrafficSample[] {
    const windowMs = MONITOR_PERIOD_META[period].millis;
    return samples.filter((s) => s.timestampMillis >= nowMillis - windowMs && s.timestampMillis <= nowMillis);
  },

  totals(samples: TrafficSample[]): TrafficTotals {
    const sorted = [...samples].sort((a, b) => a.timestampMillis - b.timestampMillis);
    let downloadBytes = 0;
    let uploadBytes = 0;
    let sampleCount = 0;
    let previous: TrafficSample | null = null;
    for (const sample of sorted) {
      if (previous && !sample.counterReset) {
        downloadBytes += delta(previous.totalDownloadBytes, sample.totalDownloadBytes) ?? 0;
        uploadBytes += delta(previous.totalUploadBytes, sample.totalUploadBytes) ?? 0;
      }
      previous = sample;
      sampleCount++;
    }
    return { downloadBytes, uploadBytes, sampleCount };
  },

  dailyTotals(samples: TrafficSample[]): DailyTrafficTotal[] {
    const byDay = new Map<string, { down: number; up: number }>();
    const sorted = [...samples].sort((a, b) => a.timestampMillis - b.timestampMillis);
    let previous: TrafficSample | null = null;
    for (const sample of sorted) {
      const key = dayKey(sample.timestampMillis);
      const down =
        previous && !sample.counterReset
          ? (delta(previous.totalDownloadBytes, sample.totalDownloadBytes) ?? 0)
          : 0;
      const up =
        previous && !sample.counterReset
          ? (delta(previous.totalUploadBytes, sample.totalUploadBytes) ?? 0)
          : 0;
      const cur = byDay.get(key) ?? { down: 0, up: 0 };
      byDay.set(key, { down: cur.down + down, up: cur.up + up });
      previous = sample;
    }
    return Array.from(byDay.entries()).map(([k, v]) => ({
      dayKey: k,
      downloadBytes: v.down,
      uploadBytes: v.up,
    }));
  },

  maxDerivedDownloadRate(samples: TrafficSample[]): number | null {
    let max: number | null = null;
    for (const s of samples) {
      if (s.derivedDownloadRate != null && (max == null || s.derivedDownloadRate > max)) {
        max = s.derivedDownloadRate;
      }
    }
    return max;
  },

  maxDerivedUploadRate(samples: TrafficSample[]): number | null {
    let max: number | null = null;
    for (const s of samples) {
      if (s.derivedUploadRate != null && (max == null || s.derivedUploadRate > max)) {
        max = s.derivedUploadRate;
      }
    }
    return max;
  },
};

export interface TrafficHistoryStore {
  load(): TrafficSample[];
  save(samples: TrafficSample[]): void;
  clear(): void;
}

const TRAFFIC_STORAGE_KEY = 'hri_traffic_history_v1';

export class LocalStorageTrafficHistoryStore implements TrafficHistoryStore {
  private readonly key: string;
  constructor(key = TRAFFIC_STORAGE_KEY) {
    this.key = key;
  }

  load(): TrafficSample[] {
    try {
      const raw = localStorage.getItem(this.key);
      if (!raw) return [];
      return TrafficHistoryCodec.decode(raw);
    } catch {
      return [];
    }
  }

  save(samples: TrafficSample[]): void {
    try {
      localStorage.setItem(this.key, TrafficHistoryCodec.encode(samples));
    } catch {
      // ignore quota errors
    }
  }

  clear(): void {
    try {
      localStorage.removeItem(this.key);
    } catch {
      // ignore
    }
  }
}

export const TrafficHistoryCodec = {
  encode(samples: TrafficSample[]): string {
    return samples
      .map((s) =>
        [
          String(s.timestampMillis),
          s.totalDownloadBytes != null ? String(s.totalDownloadBytes) : '',
          s.totalUploadBytes != null ? String(s.totalUploadBytes) : '',
          s.derivedDownloadRate != null ? String(s.derivedDownloadRate) : '',
          s.derivedUploadRate != null ? String(s.derivedUploadRate) : '',
          s.routerDownloadRate != null ? String(s.routerDownloadRate) : '',
          s.routerUploadRate != null ? String(s.routerUploadRate) : '',
          s.connected != null ? (s.connected ? '1' : '0') : '',
          s.counterReset ? '1' : '0',
        ].join('|')
      )
      .join('\n');
  },

  decode(text: string): TrafficSample[] {
    const out: TrafficSample[] = [];
    const toNum = (v: string): number | null => (/^-?\d+$/.test(v.trim()) ? Number(v.trim()) : null);
    for (const line of text.split(/\r?\n/)) {
      if (!line.trim()) continue;
      const parts = line.split('|');
      if (parts.length !== 9) continue;
      const ts = toNum(parts[0]);
      if (ts == null) continue;
      out.push({
        timestampMillis: ts,
        totalDownloadBytes: toNum(parts[1]),
        totalUploadBytes: toNum(parts[2]),
        derivedDownloadRate: toNum(parts[3]),
        derivedUploadRate: toNum(parts[4]),
        routerDownloadRate: toNum(parts[5]),
        routerUploadRate: toNum(parts[6]),
        connected: parts[7] === '1' ? true : parts[7] === '0' ? false : null,
        counterReset: parts[8] === '1',
      });
    }
    return out;
  },
};

export class TrafficHistoryRecorder {
  static readonly DEFAULT_RETENTION_MILLIS = 7 * 24 * 60 * 60 * 1000;
  static readonly DEFAULT_MAX_SAMPLES = 2000;

  private readonly store: TrafficHistoryStore;
  private readonly accumulator: TrafficHistoryAccumulator;
  private readonly retentionMillis: number;
  private readonly maxSamples: number;
  private samples: TrafficSample[] = [];
  private loaded = false;

  constructor(
    store: TrafficHistoryStore = new LocalStorageTrafficHistoryStore(),
    accumulator = new TrafficHistoryAccumulator(),
    retentionMillis = TrafficHistoryRecorder.DEFAULT_RETENTION_MILLIS,
    maxSamples = TrafficHistoryRecorder.DEFAULT_MAX_SAMPLES
  ) {
    this.store = store;
    this.accumulator = accumulator;
    this.retentionMillis = retentionMillis;
    this.maxSamples = maxSamples;
  }

  load(): TrafficSample[] {
    if (!this.loaded) {
      this.samples = [...this.store.load()].sort((a, b) => a.timestampMillis - b.timestampMillis);
      this.loaded = true;
    }
    return this.snapshot();
  }

  append(nowMillis: number, counters: TrafficCounters, minIntervalMillis = 0): TrafficStep {
    this.load();
    const last = this.samples[this.samples.length - 1];
    if (last && minIntervalMillis > 0 && nowMillis - last.timestampMillis < minIntervalMillis) {
      return { kind: 'skipped', reason: 'Интервал опроса не истёк' };
    }
    const step = this.accumulator.next(last, nowMillis, counters);
    if (step.kind === 'stored') {
      this.samples.push(step.sample);
      this.prune(nowMillis);
    }
    return step;
  }

  snapshot(): TrafficSample[] {
    return [...this.samples];
  }

  persist(): void {
    this.store.save(this.samples);
  }

  clear(): void {
    this.samples = [];
    this.loaded = true;
    this.store.clear();
  }

  private prune(nowMillis: number): void {
    const oldest = nowMillis - this.retentionMillis;
    this.samples = this.samples.filter((s) => s.timestampMillis >= oldest);
    if (this.samples.length > this.maxSamples) {
      this.samples = this.samples.slice(this.samples.length - this.maxSamples);
    }
  }
}
