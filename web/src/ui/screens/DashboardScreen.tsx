import React, { useState } from 'react';
import {
  Activity,
  Bug,
  Cpu,
  KeyRound,
  MessageSquare,
  Radio,
  RefreshCw,
  ScanSearch,
  Settings,
  Smartphone,
  Users,
  Wifi,
  Wrench,
} from 'lucide-react';
import { AuthSessionState, ConnectionState } from '../../core/models/diagnosticModels';
import { NetworkUtils } from '../../core/utils/NetworkUtils';
import { useAppState } from '../../state/AppStateContext';
import {
  ConnectionStatusBadge,
} from '../components/DiagnosticComponents';
import {
  CompactMetricPairRow,
  HeroStatusPill,
  InspectorCard,
  QuickTile,
  SectionHeader,
  SwitchToggle,
  WifiDisableWarningDialog,
} from '../components/InspectorUI';
import {
  CircularSignalGauge,
  computeSignalColor,
  DualTrafficWaveChart,
  HuaweiFanEmblem,
  RouterHeroVisual,
  SignalBarsIndicator,
} from '../components/VisualIndicators';
import { BrandColors } from '../theme/palette';

export interface DashboardScreenProps {
  onNavigate: (route: string) => void;
}

export const DashboardScreen: React.FC<DashboardScreenProps> = ({ onNavigate }) => {
  const {
    snapshot,
    controlState,
    palette,
    setShowLoginDialog,
    runDiagnostics,
    setMobileDataEnabled,
    setWifiEnabled,
  } = useAppState();

  const [confirmWifiOff, setConfirmWifiOff] = useState(false);

  const isAuth = snapshot.sessionInfo.state === AuthSessionState.AUTHENTICATED;
  const isProbing = snapshot.connectionState === ConnectionState.PROBING;
  const isConnected = snapshot.connectionState === ConnectionState.CONNECTED;
  const signalColor = computeSignalColor(snapshot.radioSignal.rssiDbm, snapshot.mobileNetwork.signalBars);

  const unreadSmsCount = controlState.smsInbox.filter((m) => m.unread).length;
  const dlRate = snapshot.trafficStats.currentDownloadRateBytesPerSec ?? 0;
  const ulRate = snapshot.trafficStats.currentUploadRateBytesPerSec ?? 0;

  return (
    <div className="space-y-4">
      {/* Header */}
      <div className="flex items-center justify-between gap-3">
        <div className="flex items-center gap-3 min-w-0">
          <HuaweiFanEmblem size={30} />
          <div className="min-w-0">
            <h1 className="font-display text-xl sm:text-2xl font-bold text-white truncate">
              {snapshot.deviceInfo.model.value || 'Huawei Роутер'}
            </h1>
            <p className="text-xs font-mono-code text-[#98ACD0] truncate">
              {snapshot.targetHost} • {snapshot.activeProtocolUsed || snapshot.protocolMode}
            </p>
          </div>
        </div>
        <div className="flex items-center gap-2 shrink-0">
          <ConnectionStatusBadge state={snapshot.connectionState} />
          <button
            type="button"
            onClick={() => void runDiagnostics()}
            disabled={isProbing}
            title="Обновить телеметрию"
            className="p-2.5 rounded-xl bg-[#1A254D]/80 border border-[#283768] text-[#22D3EE] hover:border-[#22D3EE]/60 disabled:opacity-50 transition"
          >
            <RefreshCw className={`w-4 h-4 ${isProbing ? 'animate-spin' : ''}`} />
          </button>
          <button
            type="button"
            onClick={() => onNavigate('settings')}
            title="Настройки"
            className="p-2.5 rounded-xl bg-[#1A254D]/80 border border-[#283768] text-[#98ACD0] hover:text-white transition"
          >
            <Settings className="w-4 h-4" />
          </button>
        </div>
      </div>

      {/* Hero Status Card */}
      <InspectorCard palette={palette} highlighted premiumSheen>
        <div className="flex flex-col sm:flex-row items-start sm:items-center gap-4">
          <RouterHeroVisual isConnected={isConnected} accentColor={signalColor} size={98} />
          <div className="flex-1 min-w-0 space-y-2.5 w-full">
            <HeroStatusPill
              title={
                isConnected
                  ? snapshot.mobileNetwork.operatorName || 'Подключено к роутеру'
                  : snapshot.connectionState === ConnectionState.UNREACHABLE
                    ? 'Роутер недоступен'
                    : 'Ожидание подключения'
              }
              subtitle={snapshot.summaryMessage}
              color={
                isConnected
                  ? BrandColors.success
                  : snapshot.connectionState === ConnectionState.UNREACHABLE
                    ? BrandColors.error
                    : BrandColors.cyan
              }
              containerColor={
                isConnected
                  ? BrandColors.successContainer
                  : snapshot.connectionState === ConnectionState.UNREACHABLE
                    ? BrandColors.errorContainer
                    : BrandColors.cyanMuted
              }
              leadingCheck={isConnected}
            />

            <div className="flex flex-wrap items-center gap-2 pt-1">
              {!isAuth ? (
                <button
                  type="button"
                  onClick={() => setShowLoginDialog(true)}
                  className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-[#22D3EE] text-[#060A1F] text-xs font-bold hover:brightness-110 transition"
                >
                  <KeyRound className="w-3.5 h-3.5" />
                  <span>Войти в WebUI</span>
                </button>
              ) : (
                <span className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-[#0E3328] border border-[#29D386]/40 text-[#29D386] text-xs font-semibold">
                  Сессия: {snapshot.sessionInfo.username}
                </span>
              )}
              <button
                type="button"
                onClick={() => onNavigate('diagnostics')}
                className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-[#1A254D] border border-[#283768] text-xs font-medium text-white hover:border-[#22D3EE]/50 transition"
              >
                <Bug className="w-3.5 h-3.5 text-[#22D3EE]" />
                <span>Диагностика</span>
              </button>
            </div>
          </div>
        </div>

        <div className="mt-4 pt-3 border-t border-white/10 grid grid-cols-2 sm:grid-cols-4 gap-2.5 text-xs">
          <div>
            <div className="text-[#98ACD0]">Тип сети</div>
            <div className="font-semibold text-white mt-0.5 truncate">
              {snapshot.mobileNetwork.networkType || '—'}
            </div>
          </div>
          <div>
            <div className="text-[#98ACD0]">Сигнал</div>
            <div className="flex items-center gap-2 mt-0.5">
              <SignalBarsIndicator
                bars={snapshot.mobileNetwork.signalBars}
                maxBars={snapshot.mobileNetwork.maxSignalBars ?? 5}
                activeColor={signalColor}
              />
              <span className="font-mono-code font-semibold text-white">
                {snapshot.radioSignal.rsrpRaw ||
                  (snapshot.mobileNetwork.signalBars != null ? `${snapshot.mobileNetwork.signalBars}/5` : '—')}
              </span>
            </div>
          </div>
          <div>
            <div className="text-[#98ACD0]">Скорость</div>
            <div className="font-mono-code font-semibold text-[#22D3EE] mt-0.5 truncate">
              ↓ {NetworkUtils.formatSpeed(dlRate)}
            </div>
          </div>
          <div>
            <div className="text-[#98ACD0]">Устройств Wi-Fi</div>
            <div className="font-mono-code font-semibold text-white mt-0.5">
              {snapshot.wifiInfo.connectedClientsCount ?? snapshot.monitoringStatus.currentWifiUser ?? '—'}
            </div>
          </div>
        </div>
      </InspectorCard>

      {/* Live Quick Switches */}
      {isAuth && (
        <InspectorCard palette={palette}>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <SwitchToggle
              checked={controlState.mobileDataEnabled ?? snapshot.mobileNetwork.mobileDataSwitch ?? false}
              disabled={controlState.isBusy}
              onChange={(next) => void setMobileDataEnabled(next)}
              label="Мобильные данные"
              subtitle={
                snapshot.mobileNetwork.internetConnected
                  ? `WAN IP: ${snapshot.mobileNetwork.wanIpAddress || 'активно'}`
                  : 'Передача данных по сотовой сети'
              }
            />
            <SwitchToggle
              checked={snapshot.wifiInfo.wifiEnabled ?? false}
              disabled={controlState.isBusy}
              onChange={(next) => {
                if (!next) setConfirmWifiOff(true);
                else void setWifiEnabled(true);
              }}
              label="Wi-Fi точка доступа"
              subtitle={snapshot.wifiInfo.ssid ? `SSID: ${snapshot.wifiInfo.ssid}` : 'Беспроводная сеть 2.4 ГГц'}
            />
          </div>
        </InspectorCard>
      )}

      {/* Quick Navigation Grid */}
      <div className="grid grid-cols-4 gap-2.5">
        <QuickTile
          title="LTE-Монитор"
          icon={<Radio className="w-4 h-4" />}
          accentColor={BrandColors.cyan}
          onClick={() => onNavigate('lte_monitor')}
          palette={palette}
        />
        <QuickTile
          title="Клиенты"
          icon={<Users className="w-4 h-4" />}
          accentColor={BrandColors.blue}
          onClick={() => onNavigate('clients')}
          palette={palette}
        />
        <QuickTile
          title={unreadSmsCount > 0 ? `SMS (${unreadSmsCount})` : 'SMS'}
          icon={<MessageSquare className="w-4 h-4" />}
          accentColor={BrandColors.success}
          onClick={() => onNavigate('sms')}
          palette={palette}
        />
        <QuickTile
          title="Сканер WebUI"
          icon={<ScanSearch className="w-4 h-4" />}
          accentColor={BrandColors.purple}
          onClick={() => onNavigate('research')}
          palette={palette}
        />
        <QuickTile
          title="Сеть"
          icon={<Activity className="w-4 h-4" />}
          accentColor={BrandColors.cyan}
          onClick={() => onNavigate('network')}
          palette={palette}
        />
        <QuickTile
          title="Wi-Fi"
          icon={<Wifi className="w-4 h-4" />}
          accentColor={BrandColors.blue}
          onClick={() => onNavigate('wifi')}
          palette={palette}
        />
        <QuickTile
          title="Инструменты"
          icon={<Wrench className="w-4 h-4" />}
          accentColor={BrandColors.warning}
          onClick={() => onNavigate('tools')}
          palette={palette}
        />
        <QuickTile
          title="Устройство"
          icon={<Cpu className="w-4 h-4" />}
          accentColor={BrandColors.purple}
          onClick={() => onNavigate('device')}
          palette={palette}
        />
      </div>

      {/* Radio Signal & Live Traffic */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
        <InspectorCard palette={palette} onClick={() => onNavigate('lte_monitor')}>
          <SectionHeader
            title="Радиосигнал"
            subtitle={
              snapshot.radioSignal.lteBand
                ? `Диапазон ${snapshot.radioSignal.lteBand} • Cell ID ${snapshot.radioSignal.cellId || '—'}`
                : 'Параметры сотовой базовой станции'
            }
            icon={<Radio className="w-4 h-4" />}
            accentColor={signalColor}
          />
          <div className="flex items-center gap-4">
            <CircularSignalGauge
              rssiDbm={snapshot.radioSignal.rssiDbm}
              signalBars={snapshot.mobileNetwork.signalBars}
              maxBars={snapshot.mobileNetwork.maxSignalBars ?? 5}
            />
            <div className="flex-1 grid grid-cols-2 gap-2 text-xs">
              <div className="rounded-xl bg-[#1A254D]/60 border border-[#283768] p-2.5">
                <div className="text-[#98ACD0]">RSRP</div>
                <div className="font-mono-code font-semibold text-white mt-0.5">
                  {snapshot.radioSignal.rsrpRaw || '—'}
                </div>
              </div>
              <div className="rounded-xl bg-[#1A254D]/60 border border-[#283768] p-2.5">
                <div className="text-[#98ACD0]">SINR</div>
                <div className="font-mono-code font-semibold text-white mt-0.5">
                  {snapshot.radioSignal.sinrRaw || '—'}
                </div>
              </div>
              <div className="rounded-xl bg-[#1A254D]/60 border border-[#283768] p-2.5">
                <div className="text-[#98ACD0]">RSRQ</div>
                <div className="font-mono-code font-semibold text-white mt-0.5">
                  {snapshot.radioSignal.rsrqRaw || '—'}
                </div>
              </div>
              <div className="rounded-xl bg-[#1A254D]/60 border border-[#283768] p-2.5">
                <div className="text-[#98ACD0]">PCI / Band</div>
                <div className="font-mono-code font-semibold text-[#22D3EE] mt-0.5 truncate">
                  {snapshot.radioSignal.pci || '—'} / {snapshot.radioSignal.lteBand || '—'}
                </div>
              </div>
            </div>
          </div>
        </InspectorCard>

        <InspectorCard palette={palette} onClick={() => onNavigate('traffic')}>
          <SectionHeader
            title="Текущий трафик"
            subtitle={`За сессию: ↓ ${NetworkUtils.formatBytes(snapshot.trafficStats.currentDownloadBytes)} / ↑ ${NetworkUtils.formatBytes(snapshot.trafficStats.currentUploadBytes)}`}
            icon={<Activity className="w-4 h-4" />}
            accentColor={BrandColors.cyan}
          />
          <CompactMetricPairRow
            leftLabel="Загрузка (↓)"
            leftValue={NetworkUtils.formatSpeed(dlRate)}
            rightLabel="Отдача (↑)"
            rightValue={NetworkUtils.formatSpeed(ulRate)}
            leftColor={BrandColors.cyan}
            rightColor={BrandColors.purple}
            palette={palette}
          />
          <div className="mt-3">
            <DualTrafficWaveChart samples={snapshot.speedHistory} palette={palette} />
          </div>
        </InspectorCard>
      </div>

      {/* Device Summary Card */}
      <InspectorCard palette={palette} onClick={() => onNavigate('device')}>
        <SectionHeader
          title="Аппаратные сведения"
          subtitle={snapshot.deviceInfo.firmwareVersion.value || 'Информация о модели и ПО'}
          icon={<Smartphone className="w-4 h-4" />}
          accentColor={BrandColors.blue}
        />
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-2.5 text-xs">
          <div>
            <div className="text-[#98ACD0]">Модель</div>
            <div className="font-semibold text-white mt-0.5 truncate">{snapshot.deviceInfo.model.value || '—'}</div>
          </div>
          <div>
            <div className="text-[#98ACD0]">WebUI</div>
            <div className="font-mono-code font-semibold text-white mt-0.5 truncate">
              {snapshot.deviceInfo.webUiVersion.value || '—'}
            </div>
          </div>
          <div>
            <div className="text-[#98ACD0]">Батарея</div>
            <div className="font-mono-code font-semibold text-white mt-0.5">
              {snapshot.monitoringStatus.batteryPercent != null
                ? `${snapshot.monitoringStatus.batteryPercent}%`
                : '—'}
            </div>
          </div>
          <div>
            <div className="text-[#98ACD0]">Время работы</div>
            <div className="font-mono-code font-semibold text-white mt-0.5">
              {NetworkUtils.formatDuration(snapshot.monitoringStatus.uptimeSeconds)}
            </div>
          </div>
        </div>
      </InspectorCard>

      <WifiDisableWarningDialog
        open={confirmWifiOff}
        onCancel={() => setConfirmWifiOff(false)}
        onConfirm={() => {
          setConfirmWifiOff(false);
          void setWifiEnabled(false);
        }}
        palette={palette}
      />
    </div>
  );
};
