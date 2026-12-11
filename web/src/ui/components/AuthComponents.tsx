import React, { useState } from 'react';
import {
  ChevronDown,
  ChevronUp,
  Eye,
  EyeOff,
  Lock,
  LogOut,
  ShieldCheck,
  Timer,
  User,
} from 'lucide-react';
import {
  AuthFamily,
  AuthFamilyLabels,
  AuthProtocolLabels,
  AuthSessionState,
  type SessionInfo,
} from '../../core/models/diagnosticModels';
import { NetworkUtils } from '../../core/utils/NetworkUtils';
import { BrandColors, type ThemePalette } from '../theme/palette';
import { AuthStatusBadge, ProvenanceBadge } from './DiagnosticComponents';
import { KeyValueRow, ModalDialog, SwitchToggle, useThemeClass } from './InspectorUI';

export interface LoginFormProps {
  hostInput: string;
  hostError: string | null;
  usernameInput: string;
  passwordInput: string;
  rememberCredentials: boolean;
  sessionInfo: SessionInfo;
  lockoutRemainingSeconds: number;
  isLoggingIn: boolean;
  onHostChanged: (v: string) => void;
  onUsernameChanged: (v: string) => void;
  onPasswordChanged: (v: string) => void;
  onRememberChanged: (v: boolean) => void;
  onLoginClick: () => void;
  onLogoutClick: () => void;
  onClearSavedClick: () => void;
  palette: ThemePalette;
}

export const RouterLoginFormContent: React.FC<LoginFormProps> = ({
  hostInput,
  hostError,
  usernameInput,
  passwordInput,
  rememberCredentials,
  sessionInfo,
  lockoutRemainingSeconds,
  isLoggingIn,
  onHostChanged,
  onUsernameChanged,
  onPasswordChanged,
  onRememberChanged,
  onLoginClick,
  onLogoutClick,
  onClearSavedClick,
  palette,
}) => {
  const cls = useThemeClass(palette);
  const [passwordVisible, setPasswordVisible] = useState(false);
  const [showUsernameOverride, setShowUsernameOverride] = useState(false);

  const isAuthenticated = sessionInfo.state === AuthSessionState.AUTHENTICATED;
  const isLockedOut = lockoutRemainingSeconds > 0;
  const outsideLocalNetwork =
    !hostError &&
    NetworkUtils.isValidHostInput(hostInput) &&
    !NetworkUtils.isPrivateOrLocalHost(hostInput);

  return (
    <div className="space-y-3">
      <div className="flex items-center justify-between gap-2">
        <span className="text-sm text-[#98ACD0]">Состояние сессии</span>
        <AuthStatusBadge state={sessionInfo.state} />
      </div>

      {sessionInfo.authProfile.family !== AuthFamily.UNKNOWN && (
        <div className="flex items-center justify-between gap-2">
          <span className="text-xs text-[#98ACD0]">
            Режим: {AuthFamilyLabels[sessionInfo.authProfile.family]}
          </span>
          <ProvenanceBadge provenance={sessionInfo.authProfile.provenance} />
        </div>
      )}

      {!isAuthenticated ? (
        <form
          className="space-y-3"
          onSubmit={(e) => {
            e.preventDefault();
            if (!isLoggingIn && !isLockedOut && passwordInput.length > 0) {
              onLoginClick();
            }
          }}
        >
          <div>
            <label className="block text-xs text-[#98ACD0] mb-1">IP-адрес роутера</label>
            <input
              type="text"
              value={hostInput}
              onChange={(e) => onHostChanged(e.target.value)}
              placeholder="192.168.8.1"
              className={`w-full rounded-xl border px-3.5 py-2.5 text-sm font-mono-code text-white outline-none transition ${
                cls.secondarySurfaceBg
              } ${
                hostError ? 'border-[#FF5F77]' : `${cls.borderSubtle} focus:border-[#22D3EE]`
              }`}
            />
            {hostError && <p className="text-xs text-[#FF5F77] mt-1">{hostError}</p>}
            {outsideLocalNetwork && (
              <p className="text-xs text-[#F5B749] mt-1">
                Адрес вне локальной сети. Вход заблокирован: пароль не уйдёт наружу.
              </p>
            )}
          </div>

          <div>
            <label className="block text-xs text-[#98ACD0] mb-1">Пароль администратора WebUI</label>
            <div className="relative flex items-center">
              <Lock className="w-4 h-4 text-[#98ACD0] absolute left-3.5 pointer-events-none" />
              <input
                type={passwordVisible ? 'text' : 'password'}
                value={passwordInput}
                onChange={(e) => onPasswordChanged(e.target.value)}
                placeholder="Введите пароль"
                className={`w-full rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} pl-10 pr-10 py-2.5 text-sm text-white outline-none focus:border-[#22D3EE] transition`}
              />
              <button
                type="button"
                onClick={() => setPasswordVisible((v) => !v)}
                className="absolute right-2.5 p-1.5 text-[#98ACD0] hover:text-white"
                aria-label={passwordVisible ? 'Скрыть пароль' : 'Показать пароль'}
              >
                {passwordVisible ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
              </button>
            </div>
            <p className="text-xs text-[#98ACD0] mt-1">
              В EMUI WebUI 6.0 (E5576) используется только пароль (логин: {usernameInput.trim() || 'admin'})
            </p>
          </div>

          <button
            type="button"
            onClick={() => setShowUsernameOverride((v) => !v)}
            className="w-full flex items-center justify-between py-1.5 px-1 text-xs text-[#98ACD0] hover:text-white"
          >
            <span>Изменить логин (по умолчанию: admin)</span>
            {showUsernameOverride ? <ChevronUp className="w-4 h-4" /> : <ChevronDown className="w-4 h-4" />}
          </button>

          {showUsernameOverride && (
            <div>
              <label className="block text-xs text-[#98ACD0] mb-1">Имя пользователя (опционально)</label>
              <div className="relative flex items-center">
                <User className="w-4 h-4 text-[#98ACD0] absolute left-3.5 pointer-events-none" />
                <input
                  type="text"
                  value={usernameInput}
                  onChange={(e) => onUsernameChanged(e.target.value)}
                  placeholder="admin"
                  className={`w-full rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} pl-10 pr-3.5 py-2.5 text-sm text-white outline-none focus:border-[#22D3EE]`}
                />
              </div>
            </div>
          )}

          <SwitchToggle
            checked={rememberCredentials}
            onChange={onRememberChanged}
            label="Сохранить пароль"
            subtitle="Локальное защищённое хранилище браузера"
          />

          {sessionInfo.rememberCredentialsEnabled && (
            <div className="flex justify-end">
              <button
                type="button"
                onClick={onClearSavedClick}
                className="text-xs text-[#98ACD0] hover:text-[#FF5F77] underline"
              >
                Удалить сохранённый пароль
              </button>
            </div>
          )}

          {isLockedOut ? (
            <div className="flex items-start gap-2.5 rounded-xl bg-[#362811] border border-[#F5B749]/40 p-3">
              <Timer className="w-4 h-4 text-[#F5B749] shrink-0 mt-0.5" />
              <div>
                <div className="text-xs font-semibold text-[#F5B749]">Роутер временно блокирует вход</div>
                <div className="text-xs text-white mt-0.5">
                  Повторная попытка возможна через {lockoutRemainingSeconds} сек.
                </div>
              </div>
            </div>
          ) : (
            (sessionInfo.state === AuthSessionState.ERROR ||
              sessionInfo.state === AuthSessionState.SESSION_EXPIRED) && (
              <div className="rounded-xl bg-[#3B1824] border border-[#FF5F77]/40 p-3 space-y-1">
                <div className="text-xs font-semibold text-[#FF5F77]">
                  {sessionInfo.errorCode ? `Ошибка авторизации (код ${sessionInfo.errorCode})` : 'Ошибка авторизации'}
                </div>
                <div className="text-xs text-white">
                  {sessionInfo.errorDetail || sessionInfo.lastError || AuthSessionStateLabelsText(sessionInfo.state)}
                </div>
                {sessionInfo.remainingAttempts != null && (
                  <div className="text-[11px] text-[#F5B749]">Осталось попыток: {sessionInfo.remainingAttempts}</div>
                )}
              </div>
            )
          )}

          <button
            type="submit"
            disabled={
              isLoggingIn ||
              isLockedOut ||
              passwordInput.length === 0 ||
              outsideLocalNetwork ||
              Boolean(hostError)
            }
            className="w-full h-11 rounded-xl font-semibold text-sm bg-[#22D3EE] text-[#060A1F] hover:brightness-110 disabled:bg-[#1A254D] disabled:text-[#6278A0] transition flex items-center justify-center gap-2"
          >
            {isLoggingIn
              ? 'Выполняется вход…'
              : isLockedOut
                ? `Заблокировано (${lockoutRemainingSeconds} с)`
                : 'Войти'}
          </button>
        </form>
      ) : (
        <div className="space-y-2">
          <KeyValueRow label="Пользователь" value={sessionInfo.username} monospace valueColor={BrandColors.success} />
          <KeyValueRow
            label="Семья и протокол"
            value={AuthProtocolLabels[sessionInfo.authProfile.protocolKind]}
          />
          {sessionInfo.rsaKeyVerified && (
            <div className="flex items-center gap-2 text-xs text-[#29D386] py-1">
              <ShieldCheck className="w-4 h-4 shrink-0" />
              <span>ServerSignature проверена • RSA-ключ получен</span>
            </div>
          )}
          <KeyValueRow
            label="Cookie / CSRF"
            value={`${sessionInfo.hasSessionCookie ? 'Cookie активны' : 'Без cookie'} • ${
              sessionInfo.hasCsrfToken ? 'CSRF готов' : 'Без CSRF'
            }`}
            valueColor={BrandColors.cyan}
          />
          <button
            type="button"
            onClick={onLogoutClick}
            className="w-full mt-2 h-11 rounded-xl border border-[#283768] text-sm font-medium text-white hover:bg-white/5 flex items-center justify-center gap-2"
          >
            <LogOut className="w-4 h-4" />
            <span>Выйти из сессии</span>
          </button>
        </div>
      )}
    </div>
  );
};

function AuthSessionStateLabelsText(state: AuthSessionState): string {
  return state === AuthSessionState.SESSION_EXPIRED ? 'Сессия истекла' : 'Проверьте данные входа';
}

export const RouterLoginDialog: React.FC<
  LoginFormProps & { open: boolean; onDismiss: () => void }
> = ({ open, onDismiss, ...props }) => (
  <ModalDialog
    open={open}
    onClose={onDismiss}
    title="Вход в роутер Huawei"
    palette={props.palette}
    footer={
      <button
        type="button"
        onClick={onDismiss}
        className="px-4 py-2 rounded-xl text-sm font-medium text-[#98ACD0] hover:text-white hover:bg-white/5"
      >
        Закрыть
      </button>
    }
  >
    <RouterLoginFormContent {...props} />
  </ModalDialog>
);
