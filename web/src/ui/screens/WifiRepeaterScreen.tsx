import React, { useEffect, useState } from 'react';
import { Link2, RadioTower, RefreshCw, Wifi } from 'lucide-react';
import { type WifiRepeaterNetwork } from '../../core/models/controlModels';
import { AuthSessionState } from '../../core/models/diagnosticModels';
import { useAppState } from '../../state/AppStateContext';
import {
  InspectorCard,
  KeyValueRow,
  ModalDialog,
  SectionHeader,
  StatusPill,
  useThemeClass,
} from '../components/InspectorUI';
import { BrandColors } from '../theme/palette';

export const WifiRepeaterScreen: React.FC = () => {
  const {
    snapshot,
    controlState,
    palette,
    fetchRepeaterStatusAndProfiles,
    scanRepeaterNetworks,
    connectRepeaterNetwork,
    setShowLoginDialog,
  } = useAppState();
  const cls = useThemeClass(palette);

  const isAuth = snapshot.sessionInfo.state === AuthSessionState.AUTHENTICATED;
  const [selectedNetwork, setSelectedNetwork] = useState<WifiRepeaterNetwork | null>(null);
  const [wifiPassword, setWifiPassword] = useState('');

  useEffect(() => {
    if (isAuth) {
      void fetchRepeaterStatusAndProfiles();
    }
  }, [isAuth, fetchRepeaterStatusAndProfiles]);

  const status = controlState.repeaterStatus;

  const openConnect = (net: WifiRepeaterNetwork) => {
    setSelectedNetwork(net);
    setWifiPassword('');
  };

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h1 className="font-display text-2xl font-bold text-white">Wi-Fi репитер / Wi-Fi Extender</h1>
          <p className="text-xs text-[#98ACD0]">
            Сканирование доступных точек доступа (/api/wlan/wifiscan) и подключение к внешней Wi-Fi сети
          </p>
        </div>
        {!isAuth ? (
          <button
            type="button"
            onClick={() => setShowLoginDialog(true)}
            className="px-3.5 py-2 rounded-xl bg-[#22D3EE] text-[#060A1F] text-xs font-semibold"
          >
            Войти как admin
          </button>
        ) : (
          <button
            type="button"
            onClick={() => void fetchRepeaterStatusAndProfiles()}
            className="px-3.5 py-2 rounded-xl border border-[#283768] text-xs font-semibold text-white hover:bg-white/5 flex items-center gap-1.5"
          >
            <RefreshCw className="w-3.5 h-3.5" />
            <span>Обновить статус</span>
          </button>
        )}
      </div>

      {/* Status */}
      <InspectorCard highlighted palette={palette}>
        <SectionHeader
          title="Статус репитера"
          subtitle="Подключение роутера к внешнему Wi-Fi источнику"
          icon={<RadioTower className="w-4 h-4" />}
          accentColor={BrandColors.cyan}
          rightSlot={
            <StatusPill
              text={status?.connected ? 'Подключён' : 'Не подключён'}
              color={status?.connected ? BrandColors.success : '#98ACD0'}
              containerColor={status?.connected ? '#0F362B' : '#1A254D'}
              leadingCheck={Boolean(status?.connected)}
            />
          }
        />
        {status ? (
          <div className="divide-y divide-[#283768]/60">
            <KeyValueRow label="Внешняя сеть (SSID)" value={status.ssid || '—'} monospace />
            <KeyValueRow label="BSSID" value={status.bssid || '—'} monospace />
            <KeyValueRow label="Сигнал" value={status.signalQuality || '—'} />
            {status.rawSummary && <KeyValueRow label="Детали" value={status.rawSummary} />}
          </div>
        ) : (
          <p className="text-xs text-[#98ACD0]">
            Нажмите «Обновить статус» после авторизации для чтения /api/wlan/wifiprofile и /api/wlan/wifidial.
          </p>
        )}
      </InspectorCard>

      {/* Scan Button & Results */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Сканирование эфира Wi-Fi"
          subtitle="Поиск ближайших точек доступа для подключения репитера"
          icon={<Wifi className="w-4 h-4" />}
          accentColor={BrandColors.blue}
          rightSlot={
            <button
              type="button"
              disabled={!isAuth || controlState.isScanningRepeater}
              onClick={() => void scanRepeaterNetworks()}
              className="px-3.5 py-2 rounded-xl bg-[#22D3EE] text-[#060A1F] text-xs font-semibold hover:brightness-110 disabled:bg-[#1A254D] disabled:text-[#6278A0] flex items-center gap-1.5"
            >
              <RefreshCw className={`w-3.5 h-3.5 ${controlState.isScanningRepeater ? 'animate-spin' : ''}`} />
              <span>{controlState.isScanningRepeater ? 'Поиск сетей…' : 'Сканировать Wi-Fi'}</span>
            </button>
          }
        />

        {controlState.repeaterScanList.length === 0 ? (
          <p className="text-xs text-[#98ACD0]">
            Нажмите «Сканировать Wi-Fi», чтобы получить список доступных точек доступа (запрос занимает 3–8 секунд).
          </p>
        ) : (
          <div className="space-y-2">
            {controlState.repeaterScanList.map((net, idx) => (
              <div
                key={`${net.ssid}-${net.mac || idx}`}
                className="rounded-xl border border-[#283768] bg-[#1A254D]/60 p-3 flex flex-wrap items-center justify-between gap-2"
              >
                <div className="min-w-0">
                  <div className="flex items-center gap-2">
                    <span className="text-sm font-semibold text-white truncate">{net.ssid || '(Скрытая сеть)'}</span>
                    {net.isConnected && (
                      <span className="px-2 py-0.5 rounded-full text-[10px] font-bold bg-[#0F362B] text-[#29D386] border border-[#29D386]/40">
                        Активна
                      </span>
                    )}
                  </div>
                  <div className="text-xs font-mono-code text-[#98ACD0]">
                    {net.securityMode || 'Open'}
                    {net.channel ? ` • Ch ${net.channel}` : ''}
                    {net.signalStrength ? ` • Сигнал ${net.signalStrength}` : ''}
                    {net.mac ? ` • ${net.mac}` : ''}
                  </div>
                </div>
                <button
                  type="button"
                  disabled={!isAuth || controlState.isBusy}
                  onClick={() => openConnect(net)}
                  className="px-3 py-1.5 rounded-xl bg-[#172C57] border border-[#22D3EE]/50 text-xs font-semibold text-[#22D3EE] hover:brightness-110 disabled:opacity-45 flex items-center gap-1.5"
                >
                  <Link2 className="w-3.5 h-3.5" />
                  <span>Подключить</span>
                </button>
              </div>
            ))}
          </div>
        )}
      </InspectorCard>

      {/* Saved Profiles */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Сохранённые профили репитера"
          subtitle={`Профилей на роутере: ${controlState.repeaterProfiles.length}`}
          icon={<Link2 className="w-4 h-4" />}
          accentColor={BrandColors.purple}
        />
        {controlState.repeaterProfiles.length === 0 ? (
          <p className="text-xs text-[#98ACD0]">Сохранённые профили Wi-Fi репитера отсутствуют или не поддерживаются прошивкой.</p>
        ) : (
          <div className="space-y-2">
            {controlState.repeaterProfiles.map((prof, idx) => (
              <div
                key={`${prof.ssid}-${idx}`}
                className="rounded-xl border border-[#283768] bg-[#1A254D]/55 p-3 flex items-center justify-between gap-2"
              >
                <div className="min-w-0">
                  <div className="text-sm font-semibold text-white truncate">{prof.ssid}</div>
                  <div className="text-xs font-mono-code text-[#98ACD0]">
                    {prof.securityMode || '—'} {prof.mac ? `• ${prof.mac}` : ''}
                  </div>
                </div>
                <button
                  type="button"
                  disabled={!isAuth || controlState.isBusy}
                  onClick={() => openConnect(prof)}
                  className="px-3 py-1.5 rounded-xl border border-[#283768] text-xs font-semibold text-white hover:border-[#22D3EE]/60"
                >
                  Выбрать
                </button>
              </div>
            ))}
          </div>
        )}
      </InspectorCard>

      <ModalDialog
        open={selectedNetwork !== null}
        onClose={() => setSelectedNetwork(null)}
        title={`Подключение к «${selectedNetwork?.ssid || ''}»`}
        palette={palette}
        footer={
          <>
            <button
              type="button"
              onClick={() => setSelectedNetwork(null)}
              className="px-4 py-2 rounded-xl text-sm font-medium text-[#98ACD0] hover:text-white"
            >
              Отмена
            </button>
            <button
              type="button"
              onClick={() => {
                if (!selectedNetwork) return;
                void connectRepeaterNetwork({
                  ssid: selectedNetwork.ssid,
                  mac: selectedNetwork.mac,
                  securityMode: selectedNetwork.securityMode,
                  password: wifiPassword || null,
                });
                setSelectedNetwork(null);
              }}
              className="px-4 py-2 rounded-xl text-sm font-semibold bg-[#22D3EE] text-[#060A1F]"
            >
              Подключиться
            </button>
          </>
        }
      >
        <div className="space-y-3">
          <div className="text-xs text-[#98ACD0]">
            Безопасность: <span className="text-white font-mono-code">{selectedNetwork?.securityMode || 'Авто'}</span>
          </div>
          <div>
            <label className="block text-xs text-[#98ACD0] mb-1">
              Пароль Wi-Fi (оставьте пустым для открытой сети)
            </label>
            <input
              type="password"
              value={wifiPassword}
              onChange={(e) => setWifiPassword(e.target.value)}
              placeholder="Ключ безопасности выбранной точки доступа"
              className={`w-full rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} px-3.5 py-2.5 text-sm text-white outline-none focus:border-[#22D3EE]`}
            />
          </div>
        </div>
      </ModalDialog>
    </div>
  );
};
