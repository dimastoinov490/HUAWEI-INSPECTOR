import React, { useEffect, useMemo, useState } from 'react';
import { Activity, Radio, RefreshCw, Trash2 } from 'lucide-react';
import {
  formatMetricValue,
  MONITOR_INTERVAL_META,
  MONITOR_PERIOD_META,
  MonitorInterval,
  MonitorPeriod,
  SIGNAL_EVENT_TYPE_LABELS,
  SIGNAL_METRIC_META,
  SignalHistoryTools,
  SignalMetric,
  signalEventDetail,
} from '../../core/monitor/MonitorModels';
import { useAppState } from '../../state/AppStateContext';
import { FilterChip, InspectorCard, KeyValueRow, MetricTile, SectionHeader } from '../components/InspectorUI';
import { SignalHistoryChart } from '../components/MonitorCharts';
import { BrandColors } from '../theme/palette';

const METRIC_COLOR: Record<SignalMetric, string> = {
  [SignalMetric.RSRP]: BrandColors.cyan,
  [SignalMetric.RSRQ]: BrandColors.blue,
  [SignalMetric.SINR]: BrandColors.success,
  [SignalMetric.RSSI]: BrandColors.warning,
  [SignalMetric.BARS]: BrandColors.purple,
};

export const LteMonitorScreen: React.FC = () => {
  const {
    snapshot,
    palette,
    signalSamples,
    signalEvents,
    monitorInterval,
    setMonitorInterval,
    refreshTelemetryOnly,
    clearSignalHistory,
  } = useAppState();

  const [selectedMetric, setSelectedMetric] = useState<SignalMetric>(SignalMetric.RSRP);
  const [selectedPeriod, setSelectedPeriod] = useState<MonitorPeriod>(MonitorPeriod.HOURS_6);
  const [nowMillis, setNowMillis] = useState<number>(() => Date.now());

  useEffect(() => {
    setNowMillis(Date.now());
  }, [signalSamples.length]);

  useEffect(() => {
    const cfg = MONITOR_INTERVAL_META[monitorInterval];
    if (!cfg.seconds) return;
    const t = setInterval(() => {
      void refreshTelemetryOnly();
    }, cfg.seconds * 1000);
    return () => clearInterval(t);
  }, [monitorInterval, refreshTelemetryOnly]);

  const filteredSamples = useMemo(
    () => SignalHistoryTools.within(signalSamples, selectedPeriod, nowMillis),
    [signalSamples, selectedPeriod, nowMillis]
  );

  const stats = useMemo(
    () => SignalHistoryTools.statistics(filteredSamples, selectedMetric),
    [filteredSamples, selectedMetric]
  );

  const r = snapshot.radioSignal;

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h1 className="font-display text-2xl font-bold text-white">LTE-Монитор сигнала</h1>
          <p className="text-xs text-[#98ACD0]">
            Отслеживание RSRP, RSRQ, SINR, RSSI, смены соты и частотного диапазона
          </p>
        </div>
        <button
          type="button"
          onClick={() => void refreshTelemetryOnly()}
          className="px-3.5 py-2 rounded-xl bg-[#22D3EE] text-[#060A1F] text-xs font-semibold hover:brightness-110 flex items-center gap-1.5"
        >
          <RefreshCw className="w-3.5 h-3.5" />
          <span>Замерить сейчас</span>
        </button>
      </div>

      {/* Live Radio Metrics */}
      <InspectorCard highlighted palette={palette}>
        <SectionHeader
          title="Текущие параметры радиоэфира"
          subtitle={`${snapshot.mobileNetwork.operatorName || 'Оператор —'} • ${snapshot.mobileNetwork.networkType || r.mode || '—'}`}
          icon={<Radio className="w-4 h-4" />}
          accentColor={BrandColors.cyan}
        />
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-2.5">
          <MetricTile
            label="RSRP"
            value={r.rsrpDbm != null ? `${r.rsrpDbm} дБм` : r.rsrpRaw || '—'}
            valueColor={BrandColors.cyan}
            monospace
            palette={palette}
          />
          <MetricTile
            label="RSRQ"
            value={r.rsrqDb != null ? `${r.rsrqDb} дБ` : r.rsrqRaw || '—'}
            valueColor={BrandColors.blue}
            monospace
            palette={palette}
          />
          <MetricTile
            label="SINR"
            value={r.sinrDb != null ? `${r.sinrDb} дБ` : r.sinrRaw || '—'}
            valueColor={BrandColors.success}
            monospace
            palette={palette}
          />
          <MetricTile
            label="RSSI"
            value={r.rssiDbm != null ? `${r.rssiDbm} дБм` : r.rssiRaw || '—'}
            valueColor={BrandColors.warning}
            monospace
            palette={palette}
          />
        </div>
        <div className="mt-3 pt-2 border-t border-[#283768]/60 grid grid-cols-1 sm:grid-cols-2 gap-x-6">
          <KeyValueRow label="Диапазон (Band)" value={r.lteBand || '—'} monospace valueColor={BrandColors.cyan} />
          <KeyValueRow label="Cell ID" value={r.cellId || '—'} monospace />
          <KeyValueRow label="PCI / EARFCN" value={`${r.pci || '—'} / ${r.earfcn || '—'}`} monospace />
          <KeyValueRow label="TAC / LAC" value={r.tac || r.lac || '—'} monospace />
        </div>
      </InspectorCard>

      {/* Chart & Filters */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="История сигнала"
          subtitle={`Точек в выборке: ${filteredSamples.length}`}
          icon={<Activity className="w-4 h-4" />}
          accentColor={BrandColors.success}
          rightSlot={
            signalSamples.length > 0 ? (
              <button
                type="button"
                onClick={clearSignalHistory}
                className="px-2.5 py-1.5 rounded-lg text-xs text-[#FF5F77] hover:bg-[#3B1824] flex items-center gap-1"
              >
                <Trash2 className="w-3.5 h-3.5" />
                <span>Очистить</span>
              </button>
            ) : undefined
          }
        />

        <div className="space-y-2.5 mb-3">
          <div className="flex flex-wrap gap-1.5">
            {(Object.values(SignalMetric) as SignalMetric[]).map((m) => (
              <FilterChip
                key={m}
                selected={selectedMetric === m}
                label={SIGNAL_METRIC_META[m].labelRu}
                accent={METRIC_COLOR[m]}
                onClick={() => setSelectedMetric(m)}
              />
            ))}
          </div>
          <div className="flex flex-wrap gap-1.5">
            {(Object.values(MonitorPeriod) as MonitorPeriod[]).map((p) => (
              <FilterChip
                key={p}
                selected={selectedPeriod === p}
                label={MONITOR_PERIOD_META[p].labelRu}
                onClick={() => {
                  setNowMillis(Date.now());
                  setSelectedPeriod(p);
                }}
              />
            ))}
          </div>
        </div>

        <SignalHistoryChart
          samples={filteredSamples}
          metric={selectedMetric}
          color={METRIC_COLOR[selectedMetric]}
          palette={palette}
        />

        <div className="grid grid-cols-3 gap-2.5 mt-3">
          <MetricTile
            label="Минимум"
            value={formatMetricValue(selectedMetric, stats.min)}
            monospace
            palette={palette}
          />
          <MetricTile
            label="Среднее"
            value={formatMetricValue(selectedMetric, stats.average)}
            valueColor={BrandColors.cyan}
            monospace
            palette={palette}
          />
          <MetricTile
            label="Максимум"
            value={formatMetricValue(selectedMetric, stats.max)}
            valueColor={BrandColors.success}
            monospace
            palette={palette}
          />
        </div>
      </InspectorCard>

      {/* Sampling Interval */}
      <InspectorCard palette={palette}>
        <div className="text-sm font-semibold text-white mb-2">Интервал опроса монитора</div>
        <div className="flex flex-wrap gap-2">
          {(Object.values(MonitorInterval) as MonitorInterval[]).map((iv) => (
            <FilterChip
              key={iv}
              selected={monitorInterval === iv}
              label={MONITOR_INTERVAL_META[iv].labelRu}
              onClick={() => setMonitorInterval(iv)}
            />
          ))}
        </div>
      </InspectorCard>

      {/* Signal Events */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Журнал переключений сети"
          subtitle={`Событий зафиксировано: ${signalEvents.length}`}
          icon={<Radio className="w-4 h-4" />}
          accentColor={BrandColors.purple}
        />
        {signalEvents.length === 0 ? (
          <p className="text-xs text-[#98ACD0]">
            Событий смены вышки, диапазона или разрыва соединения пока не зафиксировано.
          </p>
        ) : (
          <div className="space-y-2 max-h-64 overflow-y-auto pr-1">
            {[...signalEvents].reverse().slice(0, 50).map((ev, idx) => (
              <div
                key={`${ev.timestampMillis}-${idx}`}
                className="flex items-center justify-between gap-2 rounded-xl border border-[#283768] bg-[#1A254D]/55 px-3 py-2 text-xs"
              >
                <div className="min-w-0">
                  <div className="font-semibold text-white">{SIGNAL_EVENT_TYPE_LABELS[ev.type]}</div>
                  {signalEventDetail(ev) && (
                    <div className="text-[#98ACD0] font-mono-code truncate">{signalEventDetail(ev)}</div>
                  )}
                </div>
                <span className="text-[11px] font-mono-code text-[#6278A0] shrink-0">
                  {new Date(ev.timestampMillis).toLocaleTimeString('ru-RU')}
                </span>
              </div>
            ))}
          </div>
        )}
      </InspectorCard>
    </div>
  );
};
