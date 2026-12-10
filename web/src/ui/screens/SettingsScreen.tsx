import React from 'react';
import { Bug, ClipboardCopy, Palette, RefreshCw, Router, Shield } from 'lucide-react';
import {
  ProtocolScheme,
  ProtocolSchemeLabels,
  RefreshIntervalConfig,
  RefreshIntervalOption,
  ThemeStyleLabels,
  ThemeStyleOption,
} from '../../core/models/diagnosticModels';
import { useAppState } from '../../state/AppStateContext';
import { RouterLoginFormContent } from '../components/AuthComponents';
import { FilterChip, InspectorCard, SectionHeader } from '../components/InspectorUI';
import { BrandColors } from '../theme/palette';

export const SettingsScreen: React.FC<{ onNavigate: (route: string) => void }> = ({ onNavigate }) => {
  const {
    snapshot,
    palette,
    hostInput,
    hostError,
    usernameInput,
    passwordInput,
    rememberCredentials,
    lockoutRemainingSeconds,
    isLoggingIn,
    selectedProtocol,
    refreshInterval,
    themeStyle,
    setHostInput,
    applyHostPreset,
    setUsernameInput,
    setPasswordInput,
    setRememberCredentials,
    setProtocolMode,
    setRefreshInterval,
    setThemeStyle,
    login,
    logout,
    clearSavedCredentials,
    runDiagnostics,
    copyText,
    buildTextReport,
  } = useAppState();

  return (
    <div className="space-y-4">
      <div>
        <h1 className="font-display text-2xl font-bold text-white">Настройки</h1>
        <p className="text-xs text-[#98ACD0]">
          Адрес роутера Huawei, авторизация WebUI, схема протокола и оформление интерфейса
        </p>
      </div>

      {/* Router Auth & Target Host */}
      <InspectorCard highlighted palette={palette}>
        <SectionHeader
          title="Подключение и авторизация WebUI"
          subtitle="SCRAM-SHA256 + RSA publickey + Session/CSRF"
          icon={<Shield className="w-4 h-4" />}
          accentColor={BrandColors.cyan}
        />

        <div className="flex flex-wrap gap-2 mb-3">
          <FilterChip
            selected={hostInput === '192.168.8.1'}
            label="192.168.8.1 (HiLink)"
            onClick={() => applyHostPreset('192.168.8.1')}
          />
          <FilterChip
            selected={hostInput === '192.168.1.1'}
            label="192.168.1.1"
            onClick={() => applyHostPreset('192.168.1.1')}
          />
          {snapshot.detectedGatewayIp && snapshot.detectedGatewayIp !== '192.168.8.1' && (
            <FilterChip
              selected={hostInput === snapshot.detectedGatewayIp}
              label={`Шлюз: ${snapshot.detectedGatewayIp}`}
              onClick={() => applyHostPreset(snapshot.detectedGatewayIp!)}
            />
          )}
        </div>

        <RouterLoginFormContent
          hostInput={hostInput}
          hostError={hostError}
          usernameInput={usernameInput}
          passwordInput={passwordInput}
          rememberCredentials={rememberCredentials}
          sessionInfo={snapshot.sessionInfo}
          lockoutRemainingSeconds={lockoutRemainingSeconds}
          isLoggingIn={isLoggingIn}
          onHostChanged={setHostInput}
          onUsernameChanged={setUsernameInput}
          onPasswordChanged={setPasswordInput}
          onRememberChanged={setRememberCredentials}
          onLoginClick={() => void login()}
          onLogoutClick={() => void logout()}
          onClearSavedClick={clearSavedCredentials}
          palette={palette}
        />
      </InspectorCard>

      {/* Protocol & Refresh Interval */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Транспорт и автообновление"
          subtitle="Политика HTTP / HTTPS и периодичность опроса"
          icon={<Router className="w-4 h-4" />}
          accentColor={BrandColors.blue}
        />
        <div className="space-y-3">
          <div>
            <div className="text-xs text-[#98ACD0] mb-1.5">Протокол обмена</div>
            <div className="flex flex-wrap gap-2">
              {(Object.values(ProtocolScheme) as ProtocolScheme[]).map((scheme) => (
                <FilterChip
                  key={scheme}
                  selected={selectedProtocol === scheme}
                  label={ProtocolSchemeLabels[scheme]}
                  onClick={() => setProtocolMode(scheme)}
                />
              ))}
            </div>
          </div>

          <div>
            <div className="text-xs text-[#98ACD0] mb-1.5">Автообновление телеметрии</div>
            <div className="flex flex-wrap gap-2">
              {(Object.values(RefreshIntervalOption) as RefreshIntervalOption[]).map((opt) => (
                <FilterChip
                  key={opt}
                  selected={refreshInterval === opt}
                  label={RefreshIntervalConfig[opt].labelRu}
                  onClick={() => setRefreshInterval(opt)}
                />
              ))}
            </div>
          </div>
        </div>
      </InspectorCard>

      {/* Theme */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Тема оформления"
          subtitle="Стиль поверхностей и градиентов"
          icon={<Palette className="w-4 h-4" />}
          accentColor={BrandColors.purple}
        />
        <div className="flex flex-wrap gap-2">
          {(Object.values(ThemeStyleOption) as ThemeStyleOption[]).map((st) => (
            <FilterChip
              key={st}
              selected={themeStyle === st}
              label={ThemeStyleLabels[st]}
              onClick={() => setThemeStyle(st)}
            />
          ))}
        </div>
      </InspectorCard>

      {/* Quick Utility Actions */}
      <InspectorCard palette={palette}>
        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            onClick={() => void runDiagnostics()}
            className="flex-1 min-w-[160px] h-10 rounded-xl bg-[#22D3EE] text-[#060A1F] text-xs font-semibold flex items-center justify-center gap-1.5"
          >
            <RefreshCw className="w-3.5 h-3.5" />
            <span>Повторить диагностику</span>
          </button>
          <button
            type="button"
            onClick={() => onNavigate('diagnostics')}
            className="flex-1 min-w-[160px] h-10 rounded-xl border border-[#283768] text-xs font-semibold text-white hover:bg-white/5 flex items-center justify-center gap-1.5"
          >
            <Bug className="w-3.5 h-3.5 text-[#22D3EE]" />
            <span>Диагностика API</span>
          </button>
          <button
            type="button"
            onClick={() => copyText('Отчёт', buildTextReport())}
            className="flex-1 min-w-[160px] h-10 rounded-xl border border-[#283768] text-xs font-semibold text-white hover:bg-white/5 flex items-center justify-center gap-1.5"
          >
            <ClipboardCopy className="w-3.5 h-3.5 text-[#29D386]" />
            <span>Копировать отчёт</span>
          </button>
        </div>
      </InspectorCard>
    </div>
  );
};
