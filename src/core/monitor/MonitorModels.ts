import type { MobileNetworkInfo, RadioSignalInfo } from '../models/diagnosticModels';

export interface SignalSample {
  timestampMillis: number;
  rsrpDbm?: number | null;
  rsrqDb?: number | null;
  sinrDb?: number | null;
  rssiDbm?: number | null;
  bars?: number | null;
  maxBars?: number | null;
  networkType?: string | null;
  band?: string | null;
  cellId?: string | null;
  pci?: string | null;
  earfcn?: string | null;
  tac?: string | null;
  operator?: string | null;
  connectionStatus?: string | null;
  connected?: boolean | null;
}

export function signalSampleHasMeasurement(s: SignalSample): boolean {
  return (
    s.rsrpDbm != null ||
    s.rsrqDb != null ||
    s.sinrDb != null ||
    s.rssiDbm != null ||
    s.bars != null
  );
}

export const SignalSampleFactory = {
  from(radio: RadioSignalInfo, mobile: MobileNetworkInfo, timestampMillis: number): SignalSample {
    return {
      timestampMillis,
      rsrpDbm: radio.available ? (radio.rsrpDbm ?? null) : null,
      rsrqDb: radio.available ? (radio.rsrqDb ?? null) : null,
      sinrDb: radio.available ? (radio.sinrDb ?? null) : null,
      rssiDbm: radio.available ? (radio.rssiDbm ?? null) : null,
      bars: mobile.signalBars ?? null,
      maxBars: mobile.maxSignalBars ?? null,
      networkType: mobile.networkType ?? radio.mode ?? null,
      band: radio.lteBand ?? null,
      cellId: radio.cellId ?? null,
      pci: radio.pci ?? null,
      earfcn: radio.earfcn ?? null,
      tac: radio.tac ?? radio.lac ?? null,
      operator: mobile.operatorName ?? null,
      connectionStatus: mobile.connectionStatus ?? null,
      connected: mobile.internetConnected ?? null,
    };
  },
};

export enum SignalMetric {
  RSRP = 'RSRP',
  RSRQ = 'RSRQ',
  SINR = 'SINR',
  RSSI = 'RSSI',
  BARS = 'BARS',
}

export const SIGNAL_METRIC_META: Record<SignalMetric, { labelRu: string; unit: string }> = {
  [SignalMetric.RSRP]: { labelRu: 'RSRP', unit: 'дБм' },
  [SignalMetric.RSRQ]: { labelRu: 'RSRQ', unit: 'дБ' },
  [SignalMetric.SINR]: { labelRu: 'SINR', unit: 'дБ' },
  [SignalMetric.RSSI]: { labelRu: 'RSSI', unit: 'дБм' },
  [SignalMetric.BARS]: { labelRu: 'Уровень', unit: 'бар' },
};

export function signalMetricValueOf(metric: SignalMetric, sample: SignalSample): number | null {
  switch (metric) {
    case SignalMetric.RSRP:
      return sample.rsrpDbm ?? null;
    case SignalMetric.RSRQ:
      return sample.rsrqDb ?? null;
    case SignalMetric.SINR:
      return sample.sinrDb ?? null;
    case SignalMetric.RSSI:
      return sample.rssiDbm ?? null;
    case SignalMetric.BARS:
      return sample.bars ?? null;
  }
}

export interface MetricStatistics {
  metric: SignalMetric;
  count: number;
  min?: number | null;
  max?: number | null;
  average?: number | null;
}

export function formatMetricValue(metric: SignalMetric, value: number | null | undefined): string {
  if (value == null || Number.isNaN(value)) return '—';
  const unit = SIGNAL_METRIC_META[metric].unit;
  if (metric === SignalMetric.RSRQ || metric === SignalMetric.SINR) {
    return `${value.toFixed(1)} ${unit}`;
  }
  return `${Math.round(value)} ${unit}`;
}

export enum MonitorPeriod {
  HOUR_1 = 'HOUR_1',
  HOURS_6 = 'HOURS_6',
  DAY_1 = 'DAY_1',
  DAYS_7 = 'DAYS_7',
}

export const MONITOR_PERIOD_META: Record<MonitorPeriod, { millis: number; labelRu: string }> = {
  [MonitorPeriod.HOUR_1]: { millis: 60 * 60 * 1000, labelRu: '1 час' },
  [MonitorPeriod.HOURS_6]: { millis: 6 * 60 * 60 * 1000, labelRu: '6 часов' },
  [MonitorPeriod.DAY_1]: { millis: 24 * 60 * 60 * 1000, labelRu: 'Сутки' },
  [MonitorPeriod.DAYS_7]: { millis: 7 * 24 * 60 * 60 * 1000, labelRu: '7 дней' },
};

export enum MonitorInterval {
  SEC_30 = 'SEC_30',
  MIN_1 = 'MIN_1',
  MIN_5 = 'MIN_5',
  MIN_15 = 'MIN_15',
  MANUAL = 'MANUAL',
}

export const MONITOR_INTERVAL_META: Record<MonitorInterval, { seconds: number; labelRu: string }> = {
  [MonitorInterval.SEC_30]: { seconds: 30, labelRu: '30 сек' },
  [MonitorInterval.MIN_1]: { seconds: 60, labelRu: '1 мин' },
  [MonitorInterval.MIN_5]: { seconds: 300, labelRu: '5 мин' },
  [MonitorInterval.MIN_15]: { seconds: 900, labelRu: '15 мин' },
  [MonitorInterval.MANUAL]: { seconds: 0, labelRu: 'Вручную' },
};

export enum SignalEventType {
  NETWORK_TYPE_CHANGED = 'NETWORK_TYPE_CHANGED',
  CELL_CHANGED = 'CELL_CHANGED',
  BAND_CHANGED = 'BAND_CHANGED',
  OPERATOR_CHANGED = 'OPERATOR_CHANGED',
  CONNECTION_LOST = 'CONNECTION_LOST',
  CONNECTION_RESTORED = 'CONNECTION_RESTORED',
}

export const SIGNAL_EVENT_TYPE_LABELS: Record<SignalEventType, string> = {
  [SignalEventType.NETWORK_TYPE_CHANGED]: 'Смена типа сети',
  [SignalEventType.CELL_CHANGED]: 'Смена соты',
  [SignalEventType.BAND_CHANGED]: 'Смена диапазона',
  [SignalEventType.OPERATOR_CHANGED]: 'Смена оператора',
  [SignalEventType.CONNECTION_LOST]: 'Потеря соединения',
  [SignalEventType.CONNECTION_RESTORED]: 'Восстановление соединения',
};

export interface SignalEvent {
  timestampMillis: number;
  type: SignalEventType;
  from?: string | null;
  to?: string | null;
}

export function signalEventDetail(e: SignalEvent): string {
  if (e.from && e.to) return `${e.from} → ${e.to}`;
  if (e.to) return e.to;
  return '';
}

export const SignalHistoryTools = {
  within(samples: SignalSample[], period: MonitorPeriod, nowMillis: number): SignalSample[] {
    const windowMs = MONITOR_PERIOD_META[period].millis;
    return samples.filter((s) => s.timestampMillis >= nowMillis - windowMs && s.timestampMillis <= nowMillis);
  },

  statistics(samples: SignalSample[], metric: SignalMetric): MetricStatistics {
    const values = samples
      .map((s) => signalMetricValueOf(metric, s))
      .filter((v): v is number => v != null && Number.isFinite(v));
    if (values.length === 0) return { metric, count: 0 };
    let min = values[0];
    let max = values[0];
    let sum = 0;
    for (const v of values) {
      if (v < min) min = v;
      if (v > max) max = v;
      sum += v;
    }
    return {
      metric,
      count: values.length,
      min,
      max,
      average: sum / values.length,
    };
  },

  events(samples: SignalSample[]): SignalEvent[] {
    const events: SignalEvent[] = [];
    const sorted = [...samples].sort((a, b) => a.timestampMillis - b.timestampMillis);
    let previous: SignalSample | null = null;
    const addChange = (
      ts: number,
      type: SignalEventType,
      before: string | null | undefined,
      after: string | null | undefined
    ) => {
      if (!before?.trim() || !after?.trim() || before === after) return;
      events.push({ timestampMillis: ts, type, from: before, to: after });
    };
    for (const sample of sorted) {
      if (previous) {
        addChange(sample.timestampMillis, SignalEventType.NETWORK_TYPE_CHANGED, previous.networkType, sample.networkType);
        addChange(sample.timestampMillis, SignalEventType.CELL_CHANGED, previous.cellId, sample.cellId);
        addChange(sample.timestampMillis, SignalEventType.BAND_CHANGED, previous.band, sample.band);
        addChange(sample.timestampMillis, SignalEventType.OPERATOR_CHANGED, previous.operator, sample.operator);
        if (previous.connected === true && sample.connected === false) {
          events.push({
            timestampMillis: sample.timestampMillis,
            type: SignalEventType.CONNECTION_LOST,
            from: previous.connectionStatus,
            to: sample.connectionStatus,
          });
        }
        if (previous.connected === false && sample.connected === true) {
          events.push({
            timestampMillis: sample.timestampMillis,
            type: SignalEventType.CONNECTION_RESTORED,
            from: previous.connectionStatus,
            to: sample.connectionStatus,
          });
        }
      }
      previous = sample;
    }
    return events;
  },
};
