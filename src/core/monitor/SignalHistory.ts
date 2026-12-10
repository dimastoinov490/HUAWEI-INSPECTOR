import { type SignalSample, signalSampleHasMeasurement } from './MonitorModels';

export interface SignalHistoryStore {
  load(): SignalSample[];
  save(samples: SignalSample[]): void;
  clear(): void;
}

const STORAGE_KEY = 'hri_signal_history_v1';

export class LocalStorageSignalHistoryStore implements SignalHistoryStore {
  private readonly key: string;

  constructor(key = STORAGE_KEY) {
    this.key = key;
  }

  load(): SignalSample[] {
    try {
      const raw = localStorage.getItem(this.key);
      if (!raw) return [];
      return SignalHistoryCodec.decode(raw);
    } catch {
      return [];
    }
  }

  save(samples: SignalSample[]): void {
    try {
      localStorage.setItem(this.key, SignalHistoryCodec.encode(samples));
    } catch {
      // ignore storage quota errors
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

export const SignalHistoryCodec = {
  SEPARATOR: '|',
  FIELD_COUNT: 16,

  encode(samples: SignalSample[]): string {
    const clean = (v?: string | null) => (v ? v.replace(/\|/g, '/').replace(/\n/g, ' ').trim() : '');
    return samples
      .map((s) =>
        [
          String(s.timestampMillis),
          s.rsrpDbm != null ? String(s.rsrpDbm) : '',
          s.rsrqDb != null ? String(s.rsrqDb) : '',
          s.sinrDb != null ? String(s.sinrDb) : '',
          s.rssiDbm != null ? String(s.rssiDbm) : '',
          s.bars != null ? String(s.bars) : '',
          s.maxBars != null ? String(s.maxBars) : '',
          clean(s.networkType),
          clean(s.band),
          clean(s.cellId),
          clean(s.pci),
          clean(s.earfcn),
          clean(s.tac),
          clean(s.operator),
          clean(s.connectionStatus),
          s.connected != null ? (s.connected ? '1' : '0') : '',
        ].join('|')
      )
      .join('\n');
  },

  decode(text: String | string): SignalSample[] {
    const out: SignalSample[] = [];
    const lines = String(text).split(/\r?\n/);
    const toInt = (v: string): number | null => (/^-?\d+$/.test(v.trim()) ? Number(v.trim()) : null);
    const toFloat = (v: string): number | null => {
      const trimmed = v.trim();
      if (!trimmed) return null;
      const n = Number(trimmed);
      return Number.isFinite(n) ? n : null;
    };
    const unquote = (v: string): string | null => (v.trim() ? v.trim() : null);

    for (const line of lines) {
      if (!line.trim()) continue;
      const parts = line.split('|');
      if (parts.length !== 16) continue;
      const ts = toInt(parts[0]);
      if (ts == null) continue;
      out.push({
        timestampMillis: ts,
        rsrpDbm: toInt(parts[1]),
        rsrqDb: toFloat(parts[2]),
        sinrDb: toFloat(parts[3]),
        rssiDbm: toInt(parts[4]),
        bars: toInt(parts[5]),
        maxBars: toInt(parts[6]),
        networkType: unquote(parts[7]),
        band: unquote(parts[8]),
        cellId: unquote(parts[9]),
        pci: unquote(parts[10]),
        earfcn: unquote(parts[11]),
        tac: unquote(parts[12]),
        operator: unquote(parts[13]),
        connectionStatus: unquote(parts[14]),
        connected: parts[15] === '1' ? true : parts[15] === '0' ? false : null,
      });
    }
    return out;
  },
};

export class SignalHistoryRecorder {
  static readonly DEFAULT_RETENTION_MILLIS = 7 * 24 * 60 * 60 * 1000;
  static readonly DEFAULT_MAX_SAMPLES = 2000;

  private readonly store: SignalHistoryStore;
  private readonly retentionMillis: number;
  private readonly maxSamples: number;
  private samples: SignalSample[] = [];
  private loaded = false;

  constructor(
    store: SignalHistoryStore = new LocalStorageSignalHistoryStore(),
    retentionMillis = SignalHistoryRecorder.DEFAULT_RETENTION_MILLIS,
    maxSamples = SignalHistoryRecorder.DEFAULT_MAX_SAMPLES
  ) {
    this.store = store;
    this.retentionMillis = retentionMillis;
    this.maxSamples = maxSamples;
  }

  load(): SignalSample[] {
    if (!this.loaded) {
      this.samples = [...this.store.load()].sort((a, b) => a.timestampMillis - b.timestampMillis);
      this.loaded = true;
    }
    return this.snapshot();
  }

  append(sample: SignalSample, minIntervalMillis = 0): boolean {
    this.load();
    if (!signalSampleHasMeasurement(sample) && sample.connected == null) return false;
    const last = this.samples[this.samples.length - 1];
    if (last) {
      if (sample.timestampMillis <= last.timestampMillis) return false;
      if (minIntervalMillis > 0 && sample.timestampMillis - last.timestampMillis < minIntervalMillis) {
        return false;
      }
    }
    this.samples.push(sample);
    this.prune(sample.timestampMillis);
    return true;
  }

  snapshot(): SignalSample[] {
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
