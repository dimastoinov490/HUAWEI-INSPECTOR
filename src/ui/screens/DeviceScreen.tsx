import React, { useEffect, useState } from 'react';
import {
  ArrowLeft,
  BatteryCharging,
  Cpu,
  KeyRound,
  Lightbulb,
  Lock,
  Power,
  RefreshCw,
  RotateCcw,
  ShieldAlert,
  Timer,
} from 'lucide-react';
import { AuthSessionState } from '../../core/models/diagnosticModels';
import { NetworkUtils } from '../../core/utils/NetworkUtils';
import { useAppState } from '../../state/AppStateContext';
import { ConfidenceBadge } from '../components/DiagnosticComponents';
import {
  FilterChip,
  InspectorCard,
  KeyValueRow,
  ModalDialog,
  SectionHeader,
  SwitchToggle,
  useThemeClass,
} from '../components/InspectorUI';
import { BrandColors } from '../theme/palette';

const REBOOT_TIME_PRESETS = ['02:00', '03:00', '04:00', '05:00'];
const REBOOT_INTERVAL_PRESETS = [
  { days: 1, label: 'Каждый день (1 дн.)' },
  { days: 3, label: 'Каждые 3 дня' },
  { days: 7, label: 'Раз в неделю (7 дн.)' },
  { days: 14, label: 'Каждые 14 дней' },
  { days: 30, label: 'Раз в месяц (30 дн.)' },
];

export const DeviceScreen: React.FC<{ onBack: () => void }> = ({ onBack }) => {
  const {
    snapshot,
    controlState,
    palette,
    copyText,
    rebootRouter,
    shutdownRouter,
    factoryResetRouter,
    setLedEnabled,
    setAutoRebootSchedule,
    changeAdminPassword,
    fetchPinStatus,
    operatePin,
    fetchDeviceSecurityDetails,
  } = useAppState();

  const cls = useThemeClass(palette);
  const isAuth = snapshot.sessionInfo.state === AuthSessionState.AUTHENTICATED;

  const [confirmAction, setConfirmAction] = useState<'reboot' | 'shutdown' | 'reset' | null>(null);

  // Task 3: Auto-Reboot Schedule draft state
  const [rebootEnabled, setRebootEnabled] = useState(controlState.autoReboot?.enabled ?? false);
  const [rebootDays, setRebootDays] = useState(controlState.autoReboot?.intervalDays ?? 1);
  const [rebootTime, setRebootTime] = useState(controlState.autoReboot?.time ?? '03:00');

  useEffect(() => {
    if (controlState.autoReboot) {
      setRebootEnabled(controlState.autoReboot.enabled);
      setRebootDays(controlState.autoReboot.intervalDays);
      setRebootTime(controlState.autoReboot.time);
    }
  }, [controlState.autoReboot]);

  // Admin password change state
  const [currPass, setCurrPass] = useState('');
  const [newPass, setNewPass] = useState('');

  // PIN management state
  const [pinCode, setPinCode] = useState('');
  const [newPinCode, setNewPinCode] = useState('');
  const [pukCode, setPukCode] = useState('');

  const dev = snapshot.deviceInfo;
  const mon = snapshot.monitoringStatus;

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between gap-2">
        <div className="flex items-center gap-2.5 min-w-0">
          <button
            type="button"
            onClick={onBack}
            className="p-2.5 rounded-xl bg-[#1A254D]/80 border border-[#283768] text-white hover:border-[#22D3EE]/50"
          >
            <ArrowLeft className="w-4 h-4" />
          </button>
          <div className="min-w-0">
            <h1 className="font-display text-2xl font-bold text-white truncate">Устройство и питание</h1>
            <p className="text-xs text-[#98ACD0] truncate">
              {dev.model.value || 'Huawei Роутер'} • LED, расписание перезагрузки, SIM PIN
            </p>
          </div>
        </div>
      </div>

      {/* Hardware Identity */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Идентификация устройства"
          subtitle="Поля с подтверждением из /api/device/information и basic_information"
          icon={<Cpu className="w-4 h-4" />}
          accentColor={BrandColors.cyan}
        />
        <div className="space-y-1">
          {[
            dev.model,
            dev.manufacturer,
            dev.hardwareVersion,
            dev.firmwareVersion,
            dev.webUiVersion,
            dev.imei,
            dev.imsi,
            dev.iccid,
            dev.serialNumber,
            dev.platformInfo,
            dev.temperature,
          ].map((field) => (
            <div key={field.label} className="flex items-center justify-between gap-2 py-1 border-b border-white/5 last:border-0">
              <div className="flex items-center gap-2 min-w-0">
                <span className="text-xs sm:text-sm text-[#98ACD0] truncate">{field.label}</span>
              </div>
              <div className="flex items-center gap-2 shrink-0">
                <span className="font-mono-code text-xs sm:text-sm font-medium text-white">
                  {field.value || '—'}
                </span>
                <ConfidenceBadge confidence={field.confidence} />
                {field.value && (
                  <button
                    type="button"
                    onClick={() => copyText(field.label, field.value!)}
                    className="text-[11px] text-[#6278A0] hover:text-[#22D3EE]"
                  >
                    Коп.
                  </button>
                )}
              </div>
            </div>
          ))}
        </div>
      </InspectorCard>

      {/* Battery & Uptime */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Питание и время работы"
          icon={<BatteryCharging className="w-4 h-4" />}
          accentColor={BrandColors.success}
        />
        <KeyValueRow
          label="Заряд батареи"
          value={mon.batteryPercent != null ? `${mon.batteryPercent}% (${mon.batteryStatusText || 'OK'})` : '—'}
          monospace
        />
        <KeyValueRow label="Время работы (Uptime)" value={NetworkUtils.formatDuration(mon.uptimeSeconds)} monospace />
      </InspectorCard>

      {/* Task 3: LED Indicator Toggle */}
      <InspectorCard palette={palette} highlighted>
        <SectionHeader
          title="LED-индикатор"
          subtitle="Управление светодиодными индикаторами корпуса (/api/led/appctrlled)"
          icon={<Lightbulb className="w-4 h-4" />}
          accentColor={BrandColors.warning}
        />
        <SwitchToggle
          checked={controlState.ledEnabled ?? false}
          disabled={!isAuth || controlState.isBusy}
          onChange={(next) => void setLedEnabled(next)}
          label="LED-индикаторы на корпусе"
          subtitle={
            controlState.ledEnabled === true
              ? 'Индикаторы включены'
              : controlState.ledEnabled === false
                ? 'Индикаторы погашены'
                : 'Статус LED не подтверждён роутером'
          }
        />
      </InspectorCard>

      {/* Task 3: Auto-Reboot Schedule with intervalDays */}
      <InspectorCard palette={palette} highlighted>
        <SectionHeader
          title="Автоперезагрузка по расписанию"
          subtitle="Выбор интервала дней и времени перезапуска (/api/diagnosis/time_reboot)"
          icon={<Timer className="w-4 h-4" />}
          accentColor={BrandColors.purple}
        />
        <SwitchToggle
          checked={rebootEnabled}
          disabled={!isAuth || controlState.isBusy}
          onChange={setRebootEnabled}
          label="Включить автоматическую перезагрузку"
        />

        <div className="mt-3 space-y-3">
          <div>
            <div className="text-xs text-[#98ACD0] mb-1.5">Интервал повтора (дней):</div>
            <div className="flex flex-wrap gap-1.5">
              {REBOOT_INTERVAL_PRESETS.map((opt) => (
                <FilterChip
                  key={opt.days}
                  selected={rebootDays === opt.days}
                  label={opt.label}
                  accent={BrandColors.purple}
                  onClick={() => setRebootDays(opt.days)}
                />
              ))}
            </div>
          </div>

          <div>
            <div className="text-xs text-[#98ACD0] mb-1.5">Время перезагрузки:</div>
            <div className="flex flex-wrap items-center gap-2">
              {REBOOT_TIME_PRESETS.map((t) => (
                <FilterChip
                  key={t}
                  selected={rebootTime === t}
                  label={t}
                  onClick={() => setRebootTime(t)}
                />
              ))}
              <input
                type="time"
                value={rebootTime}
                onChange={(e) => setRebootTime(e.target.value)}
                className={`rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} px-3 py-1.5 text-xs font-mono-code text-white outline-none`}
              />
            </div>
          </div>

          <div className="flex justify-end">
            <button
              type="button"
              disabled={!isAuth || controlState.isBusy}
              onClick={() => void setAutoRebootSchedule(rebootEnabled, rebootDays, rebootTime)}
              className="px-4 py-2 rounded-xl bg-[#22D3EE] text-[#060A1F] text-xs font-bold disabled:opacity-45"
            >
              Сохранить расписание
            </button>
          </div>
        </div>
      </InspectorCard>

      {/* Power Control */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Управление питанием"
          subtitle="Перезагрузка, выключение или сброс к заводским настройкам"
          icon={<Power className="w-4 h-4" />}
          accentColor={BrandColors.error}
        />
        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            disabled={!isAuth || controlState.isBusy}
            onClick={() => setConfirmAction('reboot')}
            className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#1A254D] border border-[#283768] text-xs font-semibold text-white hover:border-[#22D3EE]/50 disabled:opacity-45"
          >
            <RefreshCw className="w-3.5 h-3.5 text-[#22D3EE]" />
            <span>Перезагрузить</span>
          </button>
          <button
            type="button"
            disabled={!isAuth || controlState.isBusy}
            onClick={() => setConfirmAction('shutdown')}
            className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#362811] border border-[#F5B749]/40 text-xs font-semibold text-[#F5B749] disabled:opacity-45"
          >
            <Power className="w-3.5 h-3.5" />
            <span>Выключить роутер</span>
          </button>
          <button
            type="button"
            disabled={!isAuth || controlState.isBusy}
            onClick={() => setConfirmAction('reset')}
            className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#3B1824] border border-[#FF5F77]/40 text-xs font-semibold text-[#FF5F77] disabled:opacity-45"
          >
            <RotateCcw className="w-3.5 h-3.5" />
            <span>Сброс настроек</span>
          </button>
        </div>
      </InspectorCard>

      {/* SIM PIN */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Управление PIN-кодом SIM"
          subtitle="Проверка статуса и операции с PIN/PUK (/api/pin/status, /api/pin/operate)"
          icon={<Lock className="w-4 h-4" />}
          accentColor={BrandColors.cyan}
          rightSlot={
            <button
              type="button"
              disabled={!isAuth || controlState.isBusy}
              onClick={() => void fetchPinStatus()}
              className="px-3 py-1.5 rounded-xl bg-[#1A254D] border border-[#283768] text-xs font-medium text-[#22D3EE] disabled:opacity-45"
            >
              Проверить
            </button>
          }
        />
        {controlState.pinStatus && (
          <div className="mb-3 space-y-0.5">
            <KeyValueRow
              label="Запрос PIN"
              value={
                controlState.pinStatus.pinEnabled === true
                  ? 'Включён'
                  : controlState.pinStatus.pinEnabled === false
                    ? 'Выключен'
                    : '—'
              }
            />
            <KeyValueRow label="Осталось попыток" value={String(controlState.pinStatus.remainingAttempts ?? '—')} monospace />
            {controlState.pinStatus.message && (
              <p className="text-xs text-[#F5B749]">{controlState.pinStatus.message}</p>
            )}
          </div>
        )}
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-2 mb-3">
          <input
            type="password"
            value={pinCode}
            onChange={(e) => setPinCode(e.target.value)}
            placeholder="Текущий PIN"
            className={`rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} px-3 py-2 text-xs font-mono-code text-white outline-none`}
          />
          <input
            type="password"
            value={newPinCode}
            onChange={(e) => setNewPinCode(e.target.value)}
            placeholder="Новый PIN (для смены)"
            className={`rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} px-3 py-2 text-xs font-mono-code text-white outline-none`}
          />
          <input
            type="password"
            value={pukCode}
            onChange={(e) => setPukCode(e.target.value)}
            placeholder="PUK (если требуется)"
            className={`rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} px-3 py-2 text-xs font-mono-code text-white outline-none`}
          />
        </div>
        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            disabled={!isAuth || controlState.isBusy || !pinCode}
            onClick={() => void operatePin(0, pinCode)}
            className="px-3 py-1.5 rounded-xl bg-[#22D3EE] text-[#060A1F] text-xs font-bold disabled:opacity-45"
          >
            Ввести PIN
          </button>
          <button
            type="button"
            disabled={!isAuth || controlState.isBusy || !pinCode}
            onClick={() => void operatePin(2, pinCode)}
            className="px-3 py-1.5 rounded-xl bg-[#1A254D] border border-[#283768] text-xs text-white disabled:opacity-45"
          >
            Включить запрос PIN
          </button>
          <button
            type="button"
            disabled={!isAuth || controlState.isBusy || !pinCode}
            onClick={() => void operatePin(3, pinCode)}
            className="px-3 py-1.5 rounded-xl bg-[#1A254D] border border-[#283768] text-xs text-white disabled:opacity-45"
          >
            Отключить запрос PIN
          </button>
          {newPinCode && (
            <button
              type="button"
              disabled={!isAuth || controlState.isBusy || !pinCode}
              onClick={() => void operatePin(1, pinCode, newPinCode)}
              className="px-3 py-1.5 rounded-xl bg-[#3B82F6] text-xs font-semibold text-white disabled:opacity-45"
            >
              Сменить PIN
            </button>
          )}
          {pukCode && (
            <button
              type="button"
              disabled={!isAuth || controlState.isBusy || !newPinCode}
              onClick={() => void operatePin(4, null, newPinCode, pukCode)}
              className="px-3 py-1.5 rounded-xl bg-[#F5B749] text-xs font-bold text-[#1F1403] disabled:opacity-45"
            >
              Разблокировать PUK
            </button>
          )}
        </div>
      </InspectorCard>

      {/* Admin Password */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Смена пароля администратора WebUI"
          subtitle="Отправляется с RSA-шифрованием (;enp)"
          icon={<KeyRound className="w-4 h-4" />}
          accentColor={BrandColors.blue}
        />
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-2 mb-3">
          <input
            type="password"
            value={currPass}
            onChange={(e) => setCurrPass(e.target.value)}
            placeholder="Текущий пароль"
            className={`rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} px-3 py-2 text-xs text-white outline-none`}
          />
          <input
            type="password"
            value={newPass}
            onChange={(e) => setNewPass(e.target.value)}
            placeholder="Новый пароль"
            className={`rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} px-3 py-2 text-xs text-white outline-none`}
          />
        </div>
        <button
          type="button"
          disabled={!isAuth || controlState.isBusy || !currPass || !newPass}
          onClick={() => {
            void changeAdminPassword(currPass, newPass);
            setCurrPass('');
            setNewPass('');
          }}
          className="px-4 py-2 rounded-xl bg-[#3B82F6] text-xs font-semibold text-white disabled:opacity-45"
        >
          Обновить пароль
        </button>
      </InspectorCard>

      {/* Engineering Details */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Заводские и системные сведения"
          subtitle="Factory MAC, devcapacity, история входов, developer mode"
          icon={<ShieldAlert className="w-4 h-4" />}
          accentColor={BrandColors.purple}
          rightSlot={
            <button
              type="button"
              disabled={!isAuth || controlState.isBusy}
              onClick={() => void fetchDeviceSecurityDetails()}
              className="px-3 py-1.5 rounded-xl bg-[#1A254D] border border-[#283768] text-xs font-medium text-[#22D3EE] disabled:opacity-45"
            >
              Запросить
            </button>
          }
        />
        {controlState.factoryMac && <KeyValueRow label="Factory MAC" value={controlState.factoryMac} monospace />}
        {controlState.developerModeInfo && (
          <KeyValueRow
            label="Developer Mode HTML"
            value={controlState.developerModeInfo.available ? 'Доступно' : controlState.developerModeInfo.detail || 'Недоступно'}
          />
        )}
        {controlState.deviceCapacity.map((c) => (
          <KeyValueRow key={c.key} label={c.key} value={c.value} monospace />
        ))}
        {controlState.adminLoginHistory.length > 0 && (
          <div className="mt-2 pt-2 border-t border-[#283768] space-y-1">
            <div className="text-xs text-[#98ACD0]">История входов:</div>
            {controlState.adminLoginHistory.map((h, i) => (
              <div key={i} className="text-xs font-mono-code text-white">
                {h}
              </div>
            ))}
          </div>
        )}
      </InspectorCard>

      <ModalDialog
        open={confirmAction !== null}
        onClose={() => setConfirmAction(null)}
        title={
          confirmAction === 'reboot'
            ? 'Перезагрузить роутер?'
            : confirmAction === 'shutdown'
              ? 'Выключить роутер?'
              : 'Сбросить настройки до заводских?'
        }
        palette={palette}
        footer={
          <>
            <button
              type="button"
              onClick={() => setConfirmAction(null)}
              className="px-4 py-2 rounded-xl text-sm text-[#98ACD0] hover:text-white"
            >
              Отмена
            </button>
            <button
              type="button"
              onClick={() => {
                const act = confirmAction;
                setConfirmAction(null);
                if (act === 'reboot') void rebootRouter();
                if (act === 'shutdown') void shutdownRouter();
                if (act === 'reset') void factoryResetRouter();
              }}
              className="px-4 py-2 rounded-xl text-sm font-bold bg-[#FF5F77] text-[#1E050A]"
            >
              Подтвердить
            </button>
          </>
        }
      >
        <p>
          {confirmAction === 'reboot' && 'Соединение с WebUI прервётся примерно на 30–60 секунд.'}
          {confirmAction === 'shutdown' && 'Питание роутера будет отключено. Включить его снова можно только кнопкой на корпусе.'}
          {confirmAction === 'reset' && 'Все пользовательские настройки (Wi-Fi, APN, пароль) будут сброшены к заводским!'}
        </p>
      </ModalDialog>
    </div>
  );
};
