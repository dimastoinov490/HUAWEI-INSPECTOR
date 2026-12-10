import React, { useState } from 'react';
import {
  Edit3,
  Key,
  Plus,
  RadioTower,
  RefreshCw,
  Shield,
  Sliders,
  Trash2,
  Users,
  Wifi,
} from 'lucide-react';
import { AuthSessionState } from '../../core/models/diagnosticModels';
import { MacAddress } from '../../core/monitor/ClientMonitor';
import { useAppState } from '../../state/AppStateContext';
import {
  FilterChip,
  InspectorCard,
  KeyValueRow,
  SectionHeader,
  SwitchToggle,
  WifiDisableWarningDialog,
  useThemeClass,
} from '../components/InspectorUI';
import { EditWifiCredentialsDialog, WifiChannelModeDialog } from '../components/WifiControlDialogs';
import { BrandColors } from '../theme/palette';

const GUEST_DURATIONS = [
  { hours: 0, label: 'Без ограничений' },
  { hours: 1, label: '1 час' },
  { hours: 4, label: '4 часа' },
  { hours: 8, label: '8 часов' },
  { hours: 24, label: '24 часа' },
];

const MAC_FILTER_MODES = [
  { code: '0', label: 'Отключён' },
  { code: '1', label: 'Белый список (разрешить)' },
  { code: '2', label: 'Чёрный список (запретить)' },
];

export const WifiScreen: React.FC<{ onNavigate: (route: string) => void }> = ({ onNavigate }) => {
  const {
    snapshot,
    controlState,
    palette,
    setShowLoginDialog,
    setWifiEnabled,
    updatePrimaryWifiSettings,
    setWifiChannelAndMode,
    setWpsEnabled,
    triggerWpsPbc,
    setGuestWifiEnabled,
    setGuestWifiDuration,
    fetchWpsApPin,
    setWpsApPin,
    fetchHandoverSetting,
    setHandoverSetting,
    fetchMacFilterFull,
    updateMacFilter,
    showToast,
  } = useAppState();

  const cls = useThemeClass(palette);
  const isAuth = snapshot.sessionInfo.state === AuthSessionState.AUTHENTICATED;

  const [confirmWifiOff, setConfirmWifiOff] = useState(false);
  const [editCredsOpen, setEditCredsOpen] = useState(false);
  const [channelDialogOpen, setChannelDialogOpen] = useState(false);
  const [newMacInput, setNewMacInput] = useState('');
  const [wpsPinInput, setWpsPinInput] = useState('');

  const wifiCfg = controlState.wifiConfig;
  const ssid = wifiCfg?.ssid || snapshot.wifiInfo.ssid || '—';
  const authMode = wifiCfg?.authMode || snapshot.wifiInfo.securityMode || null;
  const encryption = wifiCfg?.encryption || null;
  const hidden = controlState.wifiPrimaryHidden ?? false;
  const channel = wifiCfg?.channel || snapshot.wifiInfo.channel || '0';
  const wifiMode = wifiCfg?.wifiMode || null;

  const currentMacMode = controlState.macFilterModeCode || '0';

  const handleAddMac = () => {
    const norm = MacAddress.normalize(newMacInput);
    if (!norm) {
      showToast('Введите корректный MAC-адрес (например, AA:BB:CC:11:22:33)', true);
      return;
    }
    const next = Array.from(new Set([...controlState.macFilterList, norm.toUpperCase()]));
    setNewMacInput('');
    void updateMacFilter(currentMacMode, next);
  };

  const handleRemoveMac = (mac: string) => {
    const next = controlState.macFilterList.filter((m) => m.toUpperCase() !== mac.toUpperCase());
    void updateMacFilter(currentMacMode, next);
  };

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between gap-2">
        <div>
          <h1 className="font-display text-2xl font-bold text-white">Wi-Fi и безопасность</h1>
          <p className="text-xs text-[#98ACD0]">
            Основная точка доступа, гостевой Wi-Fi, WPS, репитер и MAC-фильтрация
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

      {/* Primary Wi-Fi Card */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Основная сеть Wi-Fi"
          subtitle="Управление точкой доступа 2.4 ГГц и шифрованием"
          icon={<Wifi className="w-4 h-4" />}
          accentColor={BrandColors.cyan}
        />

        {isAuth && (
          <div className="mb-3 pb-3 border-b border-[#283768]">
            <SwitchToggle
              checked={snapshot.wifiInfo.wifiEnabled ?? false}
              disabled={controlState.isBusy}
              onChange={(next) => {
                if (!next) setConfirmWifiOff(true);
                else void setWifiEnabled(true);
              }}
              label="Передатчик Wi-Fi"
              subtitle="При отключении соединение с роутером по Wi-Fi разорвётся"
            />
          </div>
        )}

        <KeyValueRow label="Имя сети (SSID)" value={ssid} monospace />
        <KeyValueRow label="Безопасность" value={authMode || '—'} />
        <KeyValueRow label="Шифрование (Cipher)" value={encryption || '—'} />
        <KeyValueRow label="Скрытый SSID" value={hidden ? 'Скрыт (WifiBroadcast=1)' : 'Видим в поиске'} />
        <KeyValueRow label="Канал" value={channel === '0' ? 'Авто' : channel} monospace />
        <KeyValueRow label="Стандарт" value={wifiMode || '—'} />

        <div className="mt-3 pt-3 border-t border-[#283768] flex flex-wrap gap-2">
          <button
            type="button"
            disabled={!isAuth || controlState.isBusy}
            onClick={() => setEditCredsOpen(true)}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-[#22D3EE] text-[#060A1F] text-xs font-bold disabled:opacity-45"
          >
            <Edit3 className="w-3.5 h-3.5" />
            <span>Изменить SSID / пароль</span>
          </button>
          <button
            type="button"
            disabled={!isAuth || controlState.isBusy}
            onClick={() => setChannelDialogOpen(true)}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-[#1A254D] border border-[#283768] text-xs font-semibold text-white hover:border-[#22D3EE]/50 disabled:opacity-45"
          >
            <Sliders className="w-3.5 h-3.5 text-[#22D3EE]" />
            <span>Канал и режим 802.11</span>
          </button>
        </div>
      </InspectorCard>

      {/* Repeater & Clients Links */}
      <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
        <InspectorCard palette={palette} onClick={() => onNavigate('repeater')}>
          <div className="flex items-center justify-between gap-2">
            <div className="flex items-center gap-3">
              <div className="w-10 h-10 rounded-xl bg-[#172C57] text-[#22D3EE] flex items-center justify-center">
                <RadioTower className="w-5 h-5" />
              </div>
              <div>
                <div className="text-sm font-bold text-white">Wi-Fi репитер</div>
                <div className="text-xs text-[#98ACD0]">Расширение внешней сети Wi-Fi</div>
              </div>
            </div>
            <span className="text-xs text-[#22D3EE] font-semibold">Открыть →</span>
          </div>
        </InspectorCard>

        <InspectorCard palette={palette} onClick={() => onNavigate('clients')}>
          <div className="flex items-center justify-between gap-2">
            <div className="flex items-center gap-3">
              <div className="w-10 h-10 rounded-xl bg-[#281A4B] text-[#7C3AED] flex items-center justify-center">
                <Users className="w-5 h-5" />
              </div>
              <div>
                <div className="text-sm font-bold text-white">Подключённые клиенты</div>
                <div className="text-xs text-[#98ACD0]">
                  Активно: {snapshot.wifiInfo.connectedClientsCount ?? snapshot.wifiInfo.clients.length}
                </div>
              </div>
            </div>
            <span className="text-xs text-[#22D3EE] font-semibold">Список →</span>
          </div>
        </InspectorCard>
      </div>

      {/* WPS & Handover */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="WPS и Handover"
          subtitle="Быстрое подключение кнопкой PBC, AP-PIN и переключение Wi-Fi offload"
          icon={<Key className="w-4 h-4" />}
          accentColor={BrandColors.blue}
        />
        <SwitchToggle
          checked={controlState.wpsEnabled ?? snapshot.wifiInfo.wpsEnabled ?? false}
          disabled={!isAuth || controlState.isBusy}
          onChange={(next) => void setWpsEnabled(next)}
          label="WPS"
          subtitle="Включить функцию упрощённого сопряжения"
        />

        <div className="mt-3 flex flex-wrap gap-2">
          <button
            type="button"
            disabled={!isAuth || controlState.isBusy}
            onClick={() => void triggerWpsPbc()}
            className="px-3.5 py-2 rounded-xl bg-[#3B82F6] text-white text-xs font-semibold disabled:opacity-45"
          >
            Запустить WPS PBC (~2 мин)
          </button>
          <button
            type="button"
            disabled={!isAuth || controlState.isBusy}
            onClick={() => {
              void fetchWpsApPin();
              void fetchHandoverSetting();
            }}
            className="px-3.5 py-2 rounded-xl bg-[#1A254D] border border-[#283768] text-xs font-medium text-[#22D3EE] disabled:opacity-45"
          >
            Проверить PIN и Handover
          </button>
        </div>

        <div className="mt-3 pt-3 border-t border-[#283768] space-y-2">
          <div className="flex items-center gap-2">
            <input
              type="text"
              value={wpsPinInput}
              onChange={(e) => setWpsPinInput(e.target.value)}
              placeholder={controlState.wpsApPin ? `Текущий PIN: ${controlState.wpsApPin}` : 'Новый AP-PIN (8 цифр)'}
              className={`flex-1 rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} px-3 py-2 text-xs font-mono-code text-white outline-none focus:border-[#22D3EE]`}
            />
            <button
              type="button"
              disabled={!isAuth || controlState.isBusy || !wpsPinInput.trim()}
              onClick={() => {
                void setWpsApPin(wpsPinInput.trim());
                setWpsPinInput('');
              }}
              className="px-3 py-2 rounded-xl bg-[#1A254D] border border-[#283768] text-xs font-semibold text-white disabled:opacity-45"
            >
              Задать PIN
            </button>
          </div>

          {controlState.handoverSetting && (
            <SwitchToggle
              checked={controlState.handoverSetting.enabled ?? false}
              disabled={!isAuth || controlState.isBusy}
              onChange={(next) => void setHandoverSetting(next, controlState.handoverSetting?.priority)}
              label="Wi-Fi Handover (Offload)"
              subtitle={
                controlState.handoverSetting.priority
                  ? `Приоритет: ${controlState.handoverSetting.priority}`
                  : undefined
              }
            />
          )}
        </div>
      </InspectorCard>

      {/* Guest Wi-Fi */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Гостевой Wi-Fi"
          subtitle="Временный доступ для гостей с таймером отключения"
          icon={<Wifi className="w-4 h-4" />}
          accentColor={BrandColors.purple}
        />
        <SwitchToggle
          checked={controlState.guestWifiEnabled ?? snapshot.wifiInfo.guestWifiEnabled ?? false}
          disabled={!isAuth || controlState.isBusy}
          onChange={(next) => void setGuestWifiEnabled(next)}
          label="Гостевая точка доступа"
          subtitle={snapshot.wifiInfo.guestWifiSsid ? `SSID: ${snapshot.wifiInfo.guestWifiSsid}` : undefined}
        />
        <div className="mt-3">
          <div className="text-xs text-[#98ACD0] mb-1.5">Длительность работы гостевой сети:</div>
          <div className="flex flex-wrap gap-1.5">
            {GUEST_DURATIONS.map((d) => (
              <FilterChip
                key={d.hours}
                selected={controlState.guestWifiDurationHours === d.hours}
                label={d.label}
                accent={BrandColors.purple}
                onClick={() => void setGuestWifiDuration(d.hours)}
              />
            ))}
          </div>
        </div>
      </InspectorCard>

      {/* MAC Filter */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="MAC-фильтр"
          subtitle={controlState.macFilterModeLabel || 'Контроль доступа устройств по MAC-адресу'}
          icon={<Shield className="w-4 h-4" />}
          accentColor={BrandColors.warning}
          rightSlot={
            <button
              type="button"
              disabled={!isAuth || controlState.isBusy}
              onClick={() => void fetchMacFilterFull()}
              className="inline-flex items-center gap-1 px-3 py-1.5 rounded-xl bg-[#1A254D] border border-[#283768] text-xs font-medium text-[#22D3EE] disabled:opacity-45"
            >
              <RefreshCw className="w-3 h-3" />
              <span>Загрузить</span>
            </button>
          }
        />

        <div className="flex flex-wrap gap-1.5 mb-3">
          {MAC_FILTER_MODES.map((m) => (
            <FilterChip
              key={m.code}
              selected={currentMacMode === m.code}
              label={m.label}
              onClick={() => void updateMacFilter(m.code, controlState.macFilterList)}
            />
          ))}
        </div>

        <div className="flex items-center gap-2 mb-3">
          <input
            type="text"
            value={newMacInput}
            onChange={(e) => setNewMacInput(e.target.value)}
            placeholder="AA:BB:CC:DD:EE:FF"
            className={`flex-1 rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} px-3 py-2 text-xs font-mono-code text-white outline-none focus:border-[#22D3EE]`}
          />
          <button
            type="button"
            disabled={!isAuth || controlState.isBusy || !newMacInput.trim()}
            onClick={handleAddMac}
            className="inline-flex items-center gap-1 px-3 py-2 rounded-xl bg-[#22D3EE] text-[#060A1F] text-xs font-bold disabled:opacity-45"
          >
            <Plus className="w-3.5 h-3.5" />
            <span>Добавить</span>
          </button>
        </div>

        {controlState.macFilterList.length === 0 ? (
          <p className="text-xs text-[#98ACD0]">Список MAC-адресов пуст.</p>
        ) : (
          <div className="space-y-1.5">
            {controlState.macFilterList.map((mac) => (
              <div
                key={mac}
                className={`flex items-center justify-between gap-2 rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} px-3 py-2`}
              >
                <span className="font-mono-code text-xs text-white">{mac}</span>
                <button
                  type="button"
                  disabled={!isAuth || controlState.isBusy}
                  onClick={() => handleRemoveMac(mac)}
                  className="p-1.5 rounded-lg text-[#98ACD0] hover:text-[#FF5F77] transition"
                  title="Удалить MAC"
                >
                  <Trash2 className="w-3.5 h-3.5" />
                </button>
              </div>
            ))}
          </div>
        )}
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

      <EditWifiCredentialsDialog
        open={editCredsOpen}
        initialSsid={ssid === '—' ? '' : ssid}
        initialAuthMode={authMode}
        initialEncryption={encryption}
        initialHidden={hidden}
        isBusy={controlState.isBusy}
        onDismiss={() => setEditCredsOpen(false)}
        onSave={(params) => {
          setEditCredsOpen(false);
          void updatePrimaryWifiSettings(params);
        }}
        palette={palette}
      />

      <WifiChannelModeDialog
        open={channelDialogOpen}
        initialChannel={channel}
        initialWifiMode={wifiMode}
        isBusy={controlState.isBusy}
        onDismiss={() => setChannelDialogOpen(false)}
        onSave={(ch, mode) => {
          setChannelDialogOpen(false);
          void setWifiChannelAndMode(ch, mode);
        }}
        palette={palette}
      />
    </div>
  );
};
