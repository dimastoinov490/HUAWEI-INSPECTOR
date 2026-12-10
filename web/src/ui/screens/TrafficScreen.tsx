import React, { useEffect, useState } from 'react';
import { Activity, BarChart3, PieChart, RotateCcw, Sliders } from 'lucide-react';
import { AuthSessionState } from '../../core/models/diagnosticModels';
import { MONITOR_PERIOD_META, MonitorPeriod } from '../../core/monitor/MonitorModels';
import { TrafficHistoryTools } from '../../core/monitor/TrafficMonitor';
import { NetworkUtils } from '../../core/utils/NetworkUtils';
import { useAppState } from '../../state/AppStateContext';
import {
  CompactMetricPairRow,
  FilterChip,
  InspectorCard,
  KeyValueRow,
  ModalDialog,
  SectionHeader,
  SwitchToggle,
  useThemeClass,
} from '../components/InspectorUI';
import { TrafficHistoryChart } from '../components/MonitorCharts';
import { DailyTrafficBarChart, DualTrafficWaveChart, TrafficDonutChart } from '../components/VisualIndicators';
import { BrandColors } from '../theme/palette';

export const TrafficScreen: React.FC = () => {
  const {
    snapshot,
    controlState,
    palette,
    trafficSamples,
    setShowLoginDialog,
    clearTrafficStats,
    updateTrafficSettings,
    clearTrafficHistory,
  } = useAppState();

  const cls = useThemeClass(palette);
  const isAuth = snapshot.sessionInfo.state === AuthSessionState.AUTHENTICATED;

  const [period, setPeriod] = useState<MonitorPeriod>(MonitorPeriod.HOUR_1);
  const [confirmResetOpen, setConfirmResetOpen] = useState(false);

  const [startDay, setStartDay] = useState('1');
  const [dataLimit, setDataLimit] = useState('50GB');
  const [thresholdPct, setThresholdPct] = useState('90');
  const [turnOffOnLimit, setTurnOffOnLimit] = useState(false);

  useEffect(() => {
    if (controlState.trafficSettings) {
      setStartDay(String(controlState.trafficSettings.startDay));
      setDataLimit(controlState.trafficSettings.dataLimit);
      setThresholdPct(String(controlState.trafficSettings.monthThresholdPercent));
      setTurnOffOnLimit(controlState.trafficSettings.turnOffDataOnLimit);
    }
  }, [controlState.trafficSettings]);

  const stats = snapshot.trafficStats;
  const totalDl = stats.totalDownloadBytes ?? 0;
  const totalUl = stats.totalUploadBytes ?? 0;

  const filteredMonitorSamples = TrafficHistoryTools.within(trafficSamples, period, Date.now());
  const monitorTotals = TrafficHistoryTools.totals(filteredMonitorSamples);

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between gap-2">
        <div>
          <h1 className="font-display text-2xl font-bold text-white">Статистика трафика</h1>
          <p className="text-xs text-[#98ACD0]">
            Скорость в реальном времени, итоги сессии, история и лимиты пакета
          </p>
        </div>
        {!isAuth && (
          <button
            type="button"
            onClick={() => setShowLoginDialog(true)}
            className="px-3.5 py-2 rounded-xl bg-[#22D3EE] text-[#060A1F] text-xs font-bold"
          >
            Войти
          </button>
        )}
      </div>

      {/* Real-time speeds */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Текущая скорость"
          subtitle="Обновляется по данным /api/monitoring/traffic-statistics"
          icon={<Activity className="w-4 h-4" />}
          accentColor={BrandColors.cyan}
        />
        <CompactMetricPairRow
          leftLabel="Приём (↓)"
          leftValue={NetworkUtils.formatSpeed(stats.currentDownloadRateBytesPerSec)}
          rightLabel="Отдача (↑)"
          rightValue={NetworkUtils.formatSpeed(stats.currentUploadRateBytesPerSec)}
          leftColor={BrandColors.cyan}
          rightColor={BrandColors.purple}
          palette={palette}
        />
        <div className="mt-3">
          <DualTrafficWaveChart samples={snapshot.speedHistory} palette={palette} />
        </div>
      </InspectorCard>

      {/* Totals + Donut */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Счётчики объёма"
          subtitle="Сессия, месяц и общий объём с момента последнего сброса"
          icon={<PieChart className="w-4 h-4" />}
          accentColor={BrandColors.purple}
        />
        <TrafficDonutChart downloadBytes={totalDl} uploadBytes={totalUl} />
        <div className="mt-3 pt-3 border-t border-[#283768] space-y-0.5">
          <KeyValueRow
            label="Текущая сессия (↓ / ↑)"
            value={`${NetworkUtils.formatBytes(stats.currentDownloadBytes)} / ${NetworkUtils.formatBytes(stats.currentUploadBytes)}`}
            monospace
          />
          <KeyValueRow
            label="За месяц (↓ / ↑)"
            value={`${NetworkUtils.formatBytes(stats.monthDownloadBytes)} / ${NetworkUtils.formatBytes(stats.monthUploadBytes)}`}
            monospace
          />
          <KeyValueRow
            label="Сегодня использовано"
            value={NetworkUtils.formatBytes(stats.dayUsedBytes)}
            monospace
          />
          <KeyValueRow
            label="Длительность сессии"
            value={NetworkUtils.formatDuration(stats.currentConnectSeconds)}
            monospace
          />
          <KeyValueRow
            label="Общее время работы"
            value={NetworkUtils.formatDuration(stats.totalConnectSeconds)}
            monospace
          />
        </div>
      </InspectorCard>

      {/* Daily bar chart from router */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Дневная статистика роутера"
          subtitle="Данные по дням из /api/monitoring/month_statistics"
          icon={<BarChart3 className="w-4 h-4" />}
          accentColor={BrandColors.blue}
        />
        <DailyTrafficBarChart entries={stats.dailyHistory} palette={palette} />
      </InspectorCard>

      {/* Local Monitor History */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Локальный журнал скорости"
          subtitle={`За период: ↓ ${NetworkUtils.formatBytes(monitorTotals.downloadBytes)} / ↑ ${NetworkUtils.formatBytes(monitorTotals.uploadBytes)} (${monitorTotals.sampleCount} зам.)`}
          icon={<Activity className="w-4 h-4" />}
          accentColor={BrandColors.success}
          rightSlot={
            <button
              type="button"
              onClick={clearTrafficHistory}
              className="text-xs text-[#98ACD0] hover:text-[#FF5F77]"
            >
              Очистить
            </button>
          }
        />
        <div className="flex flex-wrap gap-1.5 mb-3">
          {Object.values(MonitorPeriod).map((p) => (
            <FilterChip
              key={p}
              selected={period === p}
              label={MONITOR_PERIOD_META[p].labelRu}
              onClick={() => setPeriod(p)}
            />
          ))}
        </div>
        <TrafficHistoryChart samples={filteredMonitorSamples} palette={palette} />
      </InspectorCard>

      {/* Monthly package / limit settings */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Лимит трафика и сброс"
          subtitle="Настройка расчётного дня и порога предупреждения (/api/monitoring/start_date)"
          icon={<Sliders className="w-4 h-4" />}
          accentColor={BrandColors.warning}
        />
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-3 mb-3">
          <div>
            <label className="block text-xs text-[#98ACD0] mb-1">День расчёта (1–31)</label>
            <input
              type="number"
              min={1}
              max={31}
              value={startDay}
              onChange={(e) => setStartDay(e.target.value)}
              className={`w-full rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} px-3 py-2 text-sm font-mono-code text-white outline-none focus:border-[#22D3EE]`}
            />
          </div>
          <div>
            <label className="block text-xs text-[#98ACD0] mb-1">Лимит (напр. 50GB)</label>
            <input
              type="text"
              value={dataLimit}
              onChange={(e) => setDataLimit(e.target.value)}
              className={`w-full rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} px-3 py-2 text-sm font-mono-code text-white outline-none focus:border-[#22D3EE]`}
            />
          </div>
          <div>
            <label className="block text-xs text-[#98ACD0] mb-1">Порог (%)</label>
            <input
              type="number"
              min={1}
              max={100}
              value={thresholdPct}
              onChange={(e) => setThresholdPct(e.target.value)}
              className={`w-full rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} px-3 py-2 text-sm font-mono-code text-white outline-none focus:border-[#22D3EE]`}
            />
          </div>
        </div>
        <SwitchToggle
          checked={turnOffOnLimit}
          disabled={!isAuth || controlState.isBusy}
          onChange={setTurnOffOnLimit}
          label="Отключать данные при превышении лимита"
        />
        <div className="mt-4 flex flex-wrap justify-between gap-2">
          <button
            type="button"
            disabled={!isAuth || controlState.isBusy}
            onClick={() => setConfirmResetOpen(true)}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-[#3B1824] border border-[#FF5F77]/40 text-xs font-semibold text-[#FF5F77] disabled:opacity-45"
          >
            <RotateCcw className="w-3.5 h-3.5" />
            <span>Сбросить статистику</span>
          </button>
          <button
            type="button"
            disabled={!isAuth || controlState.isBusy}
            onClick={() =>
              void updateTrafficSettings(
                Math.min(31, Math.max(1, Number(startDay) || 1)),
                dataLimit.trim() || '0',
                Math.min(100, Math.max(1, Number(thresholdPct) || 90)),
                turnOffOnLimit
              )
            }
            className="px-4 py-2 rounded-xl bg-[#22D3EE] text-[#060A1F] text-xs font-bold disabled:opacity-45"
          >
            Сохранить лимит
          </button>
        </div>
      </InspectorCard>

      <ModalDialog
        open={confirmResetOpen}
        onClose={() => setConfirmResetOpen(false)}
        title="Сбросить счётчики трафика?"
        palette={palette}
        footer={
          <>
            <button
              type="button"
              onClick={() => setConfirmResetOpen(false)}
              className="px-4 py-2 rounded-xl text-sm text-[#98ACD0] hover:text-white"
            >
              Отмена
            </button>
            <button
              type="button"
              onClick={() => {
                setConfirmResetOpen(false);
                void clearTrafficStats();
              }}
              className="px-4 py-2 rounded-xl text-sm font-bold bg-[#FF5F77] text-[#1E050A]"
            >
              Сбросить
            </button>
          </>
        }
      >
        <p>Накопленная статистика трафика на маршрутизаторе будет обнулена (/api/monitoring/clear-traffic).</p>
      </ModalDialog>
    </div>
  );
};
