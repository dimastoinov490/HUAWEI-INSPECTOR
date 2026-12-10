import React, { useEffect, useState } from 'react';
import {
  Activity,
  Globe,
  Layers,
  Radio,
  RefreshCw,
  Search,
  Settings2,
  Signal,
  Sliders,
} from 'lucide-react';
import { AuthSessionState } from '../../core/models/diagnosticModels';
import { LteBandMask } from '../../core/repository/LteBandMask';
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
import { BrandColors } from '../theme/palette';

const NETWORK_MODES = [
  { code: '00', label: 'Авто (4G/3G/2G)' },
  { code: '03', label: 'Только 4G (LTE)' },
  { code: '02', label: 'Только 3G (WCDMA)' },
  { code: '01', label: 'Только 2G (GSM)' },
];

const IDLE_TIMEOUT_OPTIONS = [
  { minutes: 0, label: 'Не отключать (0 мин)' },
  { minutes: 5, label: '5 мин' },
  { minutes: 10, label: '10 мин' },
  { minutes: 15, label: '15 мин' },
  { minutes: 30, label: '30 мин' },
  { minutes: 60, label: '60 мин' },
];

export const NetworkScreen: React.FC<{ onNavigate: (route: string) => void }> = ({ onNavigate }) => {
  const {
    snapshot,
    controlState,
    palette,
    setShowLoginDialog,
    setMobileDataEnabled,
    setNetworkMode,
    setLteBandLock,
    setConnectMode,
    fetchApnProfiles,
    setActiveApnProfile,
    searchPlmnList,
    registerPlmnOperator,
    fetchApnRetry,
    fetchEngineeringExtras,
  } = useAppState();

  const cls = useThemeClass(palette);
  const isAuth = snapshot.sessionInfo.state === AuthSessionState.AUTHENTICATED;

  // Task 3: LTE Band Lock Dialog State
  const [bandDialogOpen, setBandDialogOpen] = useState(false);
  const [selectedBands, setSelectedBands] = useState<string[]>(['ALL']);
  const [bandDialogNetMode, setBandDialogNetMode] = useState<string>('03');

  // Task 3: Connect Mode local state synced from controlState
  const [autoConnectDraft, setAutoConnectDraft] = useState<boolean>(controlState.connectModeAuto ?? true);
  const [idleMinutesDraft, setIdleMinutesDraft] = useState<number>(controlState.connectModeIdleMinutes ?? 0);

  useEffect(() => {
    setAutoConnectDraft(controlState.connectModeAuto ?? true);
    setIdleMinutesDraft(controlState.connectModeIdleMinutes ?? 0);
  }, [controlState.connectModeAuto, controlState.connectModeIdleMinutes]);

  const openBandLockDialog = () => {
    const decoded = LteBandMask.decodeSelectedBands(controlState.lteBandHex);
    setSelectedBands(decoded.length > 0 ? decoded : ['ALL']);
    setBandDialogNetMode(controlState.networkModeCode || '03');
    setBandDialogOpen(true);
  };

  const toggleBand = (bandId: string) => {
    if (bandId === 'ALL') {
      setSelectedBands(['ALL']);
      return;
    }
    setSelectedBands((prev) => {
      const filtered = prev.filter((b) => b !== 'ALL');
      if (filtered.includes(bandId)) {
        const next = filtered.filter((b) => b !== bandId);
        return next.length === 0 ? ['ALL'] : next;
      }
      return [...filtered, bandId];
    });
  };

  const activeModeLabel =
    NETWORK_MODES.find((m) => m.code === controlState.networkModeCode)?.label ||
    controlState.networkModeCode ||
    snapshot.mobileNetwork.networkMode ||
    '—';

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between gap-2">
        <div>
          <h1 className="font-display text-2xl font-bold text-white">Сотовая сеть и LTE</h1>
          <p className="text-xs text-[#98ACD0]">
            WAN, радиопараметры, частоты LTE (Band Lock), APN и выбор оператора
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

      {/* Mobile Data & IP Overview */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Подключение и WAN"
          subtitle={snapshot.mobileNetwork.operatorName || 'Статус передачи данных'}
          icon={<Globe className="w-4 h-4" />}
          accentColor={BrandColors.cyan}
        />
        {isAuth && (
          <div className="mb-3 pb-3 border-b border-[#283768]">
            <SwitchToggle
              checked={controlState.mobileDataEnabled ?? snapshot.mobileNetwork.mobileDataSwitch ?? false}
              disabled={controlState.isBusy}
              onChange={(next) => void setMobileDataEnabled(next)}
              label="Мобильные данные"
              subtitle={snapshot.mobileNetwork.internetConnected ? 'Соединение с интернетом активно' : 'Отключено'}
            />
          </div>
        )}
        <KeyValueRow label="Оператор" value={snapshot.mobileNetwork.operatorName || '—'} />
        <KeyValueRow
          label="MCC / MNC"
          value={
            snapshot.mobileNetwork.mcc || snapshot.mobileNetwork.mnc
              ? `${snapshot.mobileNetwork.mcc || '—'} / ${snapshot.mobileNetwork.mnc || '—'}`
              : '—'
          }
          monospace
        />
        <KeyValueRow label="Тип сети" value={snapshot.mobileNetwork.networkType || '—'} valueColor={BrandColors.cyan} />
        <KeyValueRow label="WAN IPv4" value={snapshot.mobileNetwork.wanIpAddress || '—'} monospace />
        <KeyValueRow label="WAN IPv6" value={snapshot.mobileNetwork.wanIpv6Address || '—'} monospace />
        <KeyValueRow label="Шлюз по умолчанию" value={snapshot.mobileNetwork.defaultGateway || '—'} monospace />
        <KeyValueRow label="DNS-серверы" value={snapshot.mobileNetwork.dnsServers || '—'} monospace />
        <KeyValueRow label="SIM-карта" value={snapshot.mobileNetwork.simStatus || '—'} />
      </InspectorCard>

      {/* Radio Signal */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Радиопараметры LTE / RSSI"
          subtitle="Детальные метрики уровня сигнала и соты"
          icon={<Signal className="w-4 h-4" />}
          accentColor={BrandColors.success}
          rightSlot={
            <button
              type="button"
              onClick={() => onNavigate('lte_monitor')}
              className="text-xs text-[#22D3EE] hover:underline font-medium"
            >
              LTE-Монитор →
            </button>
          }
        />
        <CompactMetricPairRow
          leftLabel="RSRP"
          leftValue={snapshot.radioSignal.rsrpRaw || '—'}
          rightLabel="RSRQ"
          rightValue={snapshot.radioSignal.rsrqRaw || '—'}
          palette={palette}
        />
        <div className="mt-2.5">
          <CompactMetricPairRow
            leftLabel="SINR"
            leftValue={snapshot.radioSignal.sinrRaw || '—'}
            rightLabel="RSSI"
            rightValue={snapshot.radioSignal.rssiRaw || '—'}
            palette={palette}
          />
        </div>
        <div className="mt-3 space-y-0.5">
          <KeyValueRow label="Диапазон (LTE Band)" value={snapshot.radioSignal.lteBand || '—'} monospace valueColor={BrandColors.cyan} />
          <KeyValueRow label="Cell ID" value={snapshot.radioSignal.cellId || '—'} monospace />
          <KeyValueRow label="PCI / EARFCN" value={`${snapshot.radioSignal.pci || '—'} / ${snapshot.radioSignal.earfcn || '—'}`} monospace />
          <KeyValueRow label="TAC / LAC" value={snapshot.radioSignal.tac || snapshot.radioSignal.lac || '—'} monospace />
        </div>
      </InspectorCard>

      {/* Task 3: Network Mode + LTE Band Lock */}
      <InspectorCard palette={palette} highlighted>
        <SectionHeader
          title="Режим сети и LTE Band Lock"
          subtitle="Выбор стандарта 4G/3G/2G и фиксация частот LTE (/api/net/net-mode)"
          icon={<Layers className="w-4 h-4" />}
          accentColor={BrandColors.purple}
        />
        <KeyValueRow label="Текущий режим" value={activeModeLabel} valueColor={BrandColors.cyan} />
        <KeyValueRow
          label="Активные LTE-бэнды"
          value={LteBandMask.formatBandMaskSummary(controlState.lteBandHex)}
          monospace
        />
        {controlState.networkBandHex && (
          <KeyValueRow label="NetworkBand (hex)" value={controlState.networkBandHex} monospace />
        )}

        <div className="mt-3">
          <div className="text-xs text-[#98ACD0] mb-1.5">Быстрый выбор режима сети:</div>
          <div className="flex flex-wrap gap-1.5">
            {NETWORK_MODES.map((m) => (
              <FilterChip
                key={m.code}
                selected={controlState.networkModeCode === m.code}
                label={m.label}
                onClick={() => void setNetworkMode(m.code)}
              />
            ))}
          </div>
        </div>

        <div className="mt-4 pt-3 border-t border-[#283768] flex flex-wrap items-center justify-between gap-2">
          <div className="text-xs text-[#98ACD0]">
            Маска бэндов: <span className="font-mono-code text-white">{controlState.lteBandHex || '7fffffffffffffff'}</span>
          </div>
          <button
            type="button"
            disabled={!isAuth || controlState.isBusy}
            onClick={openBandLockDialog}
            className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-[#7C3AED] text-white text-xs font-semibold hover:brightness-110 disabled:opacity-45 transition"
          >
            <Sliders className="w-3.5 h-3.5" />
            <span>Выбрать LTE-частоты (Band Lock)</span>
          </button>
        </div>

        {controlState.networkModeList.length > 0 && (
          <div className="mt-3 pt-3 border-t border-[#283768]">
            <div className="text-xs text-[#98ACD0] mb-1">Список поддерживаемых режимов (/api/net/net-mode-list):</div>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-1 text-xs">
              {controlState.networkModeList.slice(0, 8).map((item) => (
                <div key={item.key} className="flex justify-between gap-2 px-2 py-1 rounded bg-[#0C1438]/60">
                  <span className="text-[#98ACD0] font-mono-code">{item.key}</span>
                  <span className="text-white font-mono-code truncate">{item.value}</span>
                </div>
              ))}
            </div>
          </div>
        )}
      </InspectorCard>

      {/* Task 3: Connect Mode */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Режим подключения (Dial-Up)"
          subtitle="Автоподключение и таймаут простоя (/api/dialup/connectmode)"
          icon={<Settings2 className="w-4 h-4" />}
          accentColor={BrandColors.blue}
        />
        <SwitchToggle
          checked={autoConnectDraft}
          disabled={!isAuth || controlState.isBusy}
          onChange={setAutoConnectDraft}
          label="Автоматическое подключение к сети"
          subtitle="Устанавливать LTE-сессию при включении и разрывах"
        />
        <div className="mt-3">
          <div className="text-xs text-[#98ACD0] mb-1.5">Таймаут отключения при простое:</div>
          <div className="flex flex-wrap gap-1.5">
            {IDLE_TIMEOUT_OPTIONS.map((opt) => (
              <FilterChip
                key={opt.minutes}
                selected={idleMinutesDraft === opt.minutes}
                label={opt.label}
                accent={BrandColors.blue}
                onClick={() => setIdleMinutesDraft(opt.minutes)}
              />
            ))}
          </div>
        </div>
        <div className="mt-3 flex justify-end">
          <button
            type="button"
            disabled={!isAuth || controlState.isBusy}
            onClick={() => void setConnectMode(autoConnectDraft, idleMinutesDraft)}
            className="px-4 py-2 rounded-xl bg-[#22D3EE] text-[#060A1F] text-xs font-bold disabled:opacity-45"
          >
            Сохранить режим подключения
          </button>
        </div>
      </InspectorCard>

      {/* APN Profiles */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Профили APN"
          subtitle="Просмотр и переключение активной точки доступа"
          icon={<Activity className="w-4 h-4" />}
          accentColor={BrandColors.cyan}
          rightSlot={
            <button
              type="button"
              disabled={!isAuth || controlState.isBusy}
              onClick={() => void fetchApnProfiles()}
              className="px-3 py-1.5 rounded-xl bg-[#1A254D] border border-[#283768] text-xs font-medium text-[#22D3EE] hover:border-[#22D3EE]/50 disabled:opacity-45"
            >
              Загрузить APN
            </button>
          }
        />
        {controlState.apnProfiles.length === 0 ? (
          <p className="text-xs text-[#98ACD0]">
            Нажмите «Загрузить APN» для чтения профилей из /api/dialup/profiles.
          </p>
        ) : (
          <div className="space-y-2">
            {controlState.apnProfiles.map((p, idx) => (
              <div
                key={`${p.id || idx}`}
                className={`flex items-center justify-between gap-2 rounded-xl border p-3 ${
                  p.isActive ? 'border-[#29D386]/60 bg-[#0E3328]/40' : `${cls.borderSubtle} ${cls.secondarySurfaceBg}`
                }`}
              >
                <div className="min-w-0">
                  <div className="text-sm font-semibold text-white truncate">
                    {p.name} {p.isActive && <span className="text-xs text-[#29D386]">(Активен)</span>}
                  </div>
                  <div className="text-xs font-mono-code text-[#98ACD0] truncate">APN: {p.apn}</div>
                </div>
                {!p.isActive && p.id && (
                  <button
                    type="button"
                    disabled={controlState.isBusy}
                    onClick={() => void setActiveApnProfile(p.id!)}
                    className="px-3 py-1.5 rounded-lg bg-[#22D3EE] text-[#060A1F] text-xs font-semibold shrink-0"
                  >
                    Выбрать
                  </button>
                )}
              </div>
            ))}
          </div>
        )}
      </InspectorCard>

      {/* PLMN Operator Search */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Поиск и выбор оператора (PLMN)"
          subtitle="Сканирование эфира занимает 15–40 секунд"
          icon={<Search className="w-4 h-4" />}
          accentColor={BrandColors.warning}
        />
        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            disabled={!isAuth || controlState.isSearchingPlmn}
            onClick={() => void searchPlmnList()}
            className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-[#1A254D] border border-[#283768] text-xs font-semibold text-white hover:border-[#22D3EE]/50 disabled:opacity-45"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${controlState.isSearchingPlmn ? 'animate-spin' : ''}`} />
            <span>{controlState.isSearchingPlmn ? 'Сканирование эфира…' : 'Найти операторов'}</span>
          </button>
          <button
            type="button"
            disabled={!isAuth || controlState.isBusy}
            onClick={() => void registerPlmnOperator(false)}
            className="px-4 py-2 rounded-xl bg-[#22D3EE]/15 border border-[#22D3EE]/40 text-xs font-semibold text-[#22D3EE] disabled:opacity-45"
          >
            Автовыбор оператора
          </button>
        </div>

        {controlState.plmnOperators.length > 0 && (
          <div className="mt-3 space-y-2">
            {controlState.plmnOperators.map((op, idx) => (
              <div
                key={`${op.numeric}-${op.ratCode}-${idx}`}
                className={`flex items-center justify-between gap-2 rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} p-3`}
              >
                <div className="min-w-0">
                  <div className="text-sm font-semibold text-white truncate">
                    {op.fullName || op.shortName || op.numeric}
                  </div>
                  <div className="text-xs text-[#98ACD0]">
                    PLMN: <span className="font-mono-code text-white">{op.numeric}</span> • {op.ratLabel} •{' '}
                    {op.stateLabel}
                  </div>
                </div>
                <button
                  type="button"
                  disabled={controlState.isBusy}
                  onClick={() => void registerPlmnOperator(true, op.numeric, op.ratCode)}
                  className="px-3 py-1.5 rounded-lg bg-[#3B82F6] text-white text-xs font-semibold shrink-0"
                >
                  Выбрать
                </button>
              </div>
            ))}
          </div>
        )}
      </InspectorCard>

      {/* Engineering Cellular Details */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Инженерные сетевые поля"
          subtitle="Cell-info, CS/PS state, WAN Path, SIM-lock и APN retry"
          icon={<Radio className="w-4 h-4" />}
          accentColor={BrandColors.cyan}
          rightSlot={
            <button
              type="button"
              disabled={!isAuth || controlState.isBusy}
              onClick={() => {
                void fetchEngineeringExtras();
                void fetchApnRetry();
              }}
              className="px-3 py-1.5 rounded-xl bg-[#1A254D] border border-[#283768] text-xs font-medium text-[#22D3EE] disabled:opacity-45"
            >
              Запросить
            </button>
          }
        />
        {controlState.cspsState && <KeyValueRow label="CS/PS State" value={controlState.cspsState} monospace />}
        {controlState.wanPath && <KeyValueRow label="WAN Path" value={controlState.wanPath} monospace />}
        {controlState.apnRetryInfo && <KeyValueRow label="APN Retry" value={controlState.apnRetryInfo} monospace />}
        {controlState.simLockStatus && (
          <KeyValueRow
            label="SIM-Lock"
            value={
              controlState.simLockStatus.locked === true
                ? `Заблокирован (попыток: ${controlState.simLockStatus.remaining ?? '—'})`
                : controlState.simLockStatus.locked === false
                  ? 'Разблокирован'
                  : 'Неизвестно'
            }
          />
        )}
        {controlState.cellInfo.length > 0 && (
          <div className="mt-2 pt-2 border-t border-[#283768] space-y-1">
            {controlState.cellInfo.map((c) => (
              <KeyValueRow key={c.key} label={c.key} value={c.value} monospace />
            ))}
          </div>
        )}
      </InspectorCard>

      {/* LTE Band Lock Modal */}
      <ModalDialog
        open={bandDialogOpen}
        onClose={() => setBandDialogOpen(false)}
        title="Фиксация частот LTE (Band Lock)"
        palette={palette}
        footer={
          <>
            <button
              type="button"
              onClick={() => setBandDialogOpen(false)}
              className="px-4 py-2 rounded-xl text-sm text-[#98ACD0] hover:text-white"
            >
              Отмена
            </button>
            <button
              type="button"
              disabled={controlState.isBusy}
              onClick={() => {
                setBandDialogOpen(false);
                void setLteBandLock(bandDialogNetMode, controlState.networkBandHex, selectedBands);
              }}
              className="px-4 py-2 rounded-xl text-sm font-bold bg-[#22D3EE] text-[#060A1F]"
            >
              Применить маску
            </button>
          </>
        }
      >
        <div className="space-y-4">
          <div>
            <div className="text-xs text-[#98ACD0] mb-1.5">Режим сети при фиксации:</div>
            <div className="flex flex-wrap gap-1.5">
              {NETWORK_MODES.map((m) => (
                <FilterChip
                  key={m.code}
                  selected={bandDialogNetMode === m.code}
                  label={m.label}
                  onClick={() => setBandDialogNetMode(m.code)}
                />
              ))}
            </div>
          </div>

          <div>
            <div className="text-xs text-[#98ACD0] mb-1.5">Выберите диапазоны LTE:</div>
            <div className="flex flex-wrap gap-2">
              <FilterChip
                selected={selectedBands.includes('ALL')}
                label="Все диапазоны (Авто)"
                accent={BrandColors.success}
                onClick={() => toggleBand('ALL')}
              />
              {LteBandMask.SUPPORTED_BANDS.map((band) => (
                <FilterChip
                  key={band.id}
                  selected={selectedBands.includes(band.id)}
                  label={band.label}
                  accent={BrandColors.purple}
                  onClick={() => toggleBand(band.id)}
                />
              ))}
            </div>
          </div>

          <div className="rounded-xl bg-[#0C1438] border border-[#283768] p-3 text-xs space-y-1">
            <div className="text-[#98ACD0]">Вычисляемая hex-маска LTEBand:</div>
            <div className="font-mono-code font-bold text-[#22D3EE] break-all">
              {LteBandMask.calculate(selectedBands)}
            </div>
          </div>
        </div>
      </ModalDialog>
    </div>
  );
};
