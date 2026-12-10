import React, { useEffect, useState } from 'react';
import { WifiSecurity } from '../../core/repository/WifiSecurity';
import { BrandColors, type ThemePalette } from '../theme/palette';
import { FilterChip, ModalDialog, SwitchToggle, useThemeClass } from './InspectorUI';

interface EditWifiCredentialsDialogProps {
  open: boolean;
  initialSsid: string;
  initialAuthMode?: string | null;
  initialEncryption?: string | null;
  initialHidden: boolean;
  isBusy: boolean;
  onDismiss: () => void;
  onSave: (params: {
    ssid: string;
    password: string | null;
    hiddenBroadcast: boolean;
    authMode: string | null;
    encryption: string | null;
  }) => void;
  palette: ThemePalette;
}

export const EditWifiCredentialsDialog: React.FC<EditWifiCredentialsDialogProps> = ({
  open,
  initialSsid,
  initialAuthMode,
  initialEncryption,
  initialHidden,
  isBusy,
  onDismiss,
  onSave,
  palette,
}) => {
  const cls = useThemeClass(palette);
  const [ssid, setSsid] = useState(initialSsid);
  const [password, setPassword] = useState('');
  const [authMode, setAuthMode] = useState(
    WifiSecurity.normalizeAuthForWrite(initialAuthMode) || WifiSecurity.WPA2_PSK
  );
  const [encryption, setEncryption] = useState(
    WifiSecurity.normalizeEncryptionForWrite(initialEncryption) || WifiSecurity.AES
  );
  const [hidden, setHidden] = useState(initialHidden);

  useEffect(() => {
    if (open) {
      setSsid(initialSsid);
      setPassword('');
      setAuthMode(WifiSecurity.normalizeAuthForWrite(initialAuthMode) || WifiSecurity.WPA2_PSK);
      setEncryption(WifiSecurity.normalizeEncryptionForWrite(initialEncryption) || WifiSecurity.AES);
      setHidden(initialHidden);
    }
  }, [open, initialSsid, initialAuthMode, initialEncryption, initialHidden]);

  const supportsCipher = WifiSecurity.supportsCipher(authMode);
  const pwError = password ? WifiSecurity.passwordError(authMode, password) : null;
  const authChoices = WifiSecurity.authChoices(initialAuthMode);
  const encChoices = WifiSecurity.encryptionChoices(initialEncryption);

  return (
    <ModalDialog
      open={open}
      onClose={onDismiss}
      title="Настройки основной сети Wi-Fi"
      palette={palette}
      footer={
        <>
          <button
            type="button"
            onClick={onDismiss}
            className="px-4 py-2 rounded-xl text-sm text-[#98ACD0] hover:text-white"
          >
            Отмена
          </button>
          <button
            type="button"
            disabled={isBusy || !ssid.trim() || Boolean(pwError)}
            onClick={() =>
              onSave({
                ssid: ssid.trim(),
                password: password.length > 0 ? password : null,
                hiddenBroadcast: hidden,
                authMode,
                encryption: supportsCipher ? encryption : null,
              })
            }
            className="px-4 py-2 rounded-xl text-sm font-semibold bg-[#22D3EE] text-[#060A1F] disabled:opacity-45"
          >
            Сохранить
          </button>
        </>
      }
    >
      <div className="space-y-3">
        <div>
          <label className="block text-xs text-[#98ACD0] mb-1">Имя сети (SSID)</label>
          <input
            type="text"
            value={ssid}
            onChange={(e) => setSsid(e.target.value)}
            className={`w-full rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} px-3.5 py-2.5 text-sm text-white outline-none focus:border-[#22D3EE]`}
          />
        </div>

        <div>
          <label className="block text-xs text-[#98ACD0] mb-1">
            Новый пароль (оставьте пустым, чтобы не менять)
          </label>
          <input
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            placeholder={authMode === WifiSecurity.WEP ? '5/13 символов или 10/26 hex' : 'Минимум 8 символов'}
            className={`w-full rounded-xl border ${
              pwError ? 'border-[#FF5F77]' : `${cls.borderSubtle} focus:border-[#22D3EE]`
            } ${cls.secondarySurfaceBg} px-3.5 py-2.5 text-sm text-white outline-none`}
          />
          {pwError && <p className="text-xs text-[#FF5F77] mt-1">{pwError}</p>}
        </div>

        <div>
          <label className="block text-xs text-[#98ACD0] mb-1.5">Режим безопасности</label>
          <div className="flex flex-wrap gap-1.5">
            {authChoices.map((mode) => (
              <FilterChip
                key={mode}
                selected={authMode === mode}
                label={mode}
                onClick={() => setAuthMode(mode)}
              />
            ))}
          </div>
        </div>

        {supportsCipher && (
          <div>
            <label className="block text-xs text-[#98ACD0] mb-1.5">Шифрование (Cipher)</label>
            <div className="flex flex-wrap gap-1.5">
              {encChoices.map((enc) => (
                <FilterChip
                  key={enc}
                  selected={encryption === enc}
                  label={enc}
                  accent={BrandColors.purple}
                  onClick={() => setEncryption(enc)}
                />
              ))}
            </div>
          </div>
        )}

        <SwitchToggle
          checked={hidden}
          onChange={setHidden}
          label="Скрыть SSID (WifiBroadcast=1)"
          subtitle="Точка доступа не будет отображаться в общем поиске"
        />
      </div>
    </ModalDialog>
  );
};

interface WifiChannelModeDialogProps {
  open: boolean;
  initialChannel?: string | null;
  initialWifiMode?: string | null;
  isBusy: boolean;
  onDismiss: () => void;
  onSave: (channel: string, wifiMode: string) => void;
  palette: ThemePalette;
}

export const WifiChannelModeDialog: React.FC<WifiChannelModeDialogProps> = ({
  open,
  initialChannel,
  initialWifiMode,
  isBusy,
  onDismiss,
  onSave,
  palette,
}) => {
  const [channel, setChannel] = useState(initialChannel?.trim() || '0');
  const [wifiMode, setWifiMode] = useState(initialWifiMode?.trim() || WifiSecurity.wifiModes[0]);

  useEffect(() => {
    if (open) {
      setChannel(initialChannel?.trim() || '0');
      setWifiMode(initialWifiMode?.trim() || WifiSecurity.wifiModes[0]);
    }
  }, [open, initialChannel, initialWifiMode]);

  const channels = WifiSecurity.channelChoices(initialChannel);
  const modes = WifiSecurity.wifiModeChoices(initialWifiMode);

  return (
    <ModalDialog
      open={open}
      onClose={onDismiss}
      title="Канал и стандарт Wi-Fi"
      palette={palette}
      footer={
        <>
          <button
            type="button"
            onClick={onDismiss}
            className="px-4 py-2 rounded-xl text-sm text-[#98ACD0] hover:text-white"
          >
            Отмена
          </button>
          <button
            type="button"
            disabled={isBusy}
            onClick={() => onSave(channel, wifiMode)}
            className="px-4 py-2 rounded-xl text-sm font-semibold bg-[#22D3EE] text-[#060A1F] disabled:opacity-45"
          >
            Применить
          </button>
        </>
      }
    >
      <div className="space-y-4">
        <div>
          <div className="text-xs text-[#98ACD0] mb-2">Канал Wi-Fi (2.4 ГГц)</div>
          <div className="flex flex-wrap gap-1.5">
            {channels.map((ch) => (
              <FilterChip
                key={ch.value}
                selected={channel === ch.value}
                label={ch.label}
                onClick={() => setChannel(ch.value)}
              />
            ))}
          </div>
        </div>
        <div>
          <div className="text-xs text-[#98ACD0] mb-2">Стандарт 802.11</div>
          <div className="flex flex-wrap gap-1.5">
            {modes.map((m) => (
              <FilterChip
                key={m}
                selected={wifiMode === m}
                label={m}
                accent={BrandColors.blue}
                onClick={() => setWifiMode(m)}
              />
            ))}
          </div>
        </div>
      </div>
    </ModalDialog>
  );
};
