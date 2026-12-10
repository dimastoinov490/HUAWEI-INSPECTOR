import React, { useCallback, useState } from 'react';
import {
  Activity,
  Archive,
  ArrowLeft,
  BarChart3,
  Globe,
  Home,
  LayoutGrid,
  Lock,
  PackageCheck,
  Radio,
  ScanSearch,
  Settings,
  ShieldCheck,
  Wifi,
  X,
} from 'lucide-react';
import { AuthSessionState, ConnectionState } from './core/models/diagnosticModels';
import { AppStateProvider, useAppState } from './state/AppStateContext';
import { RouterLoginDialog } from './ui/components/AuthComponents';
import { useThemeClass } from './ui/components/InspectorUI';
import { BrandColors } from './ui/theme/palette';
import { BackupScreen } from './ui/screens/BackupScreen';
import { ConnectedDevicesScreen } from './ui/screens/ConnectedDevicesScreen';
import { DashboardScreen } from './ui/screens/DashboardScreen';
import { DeviceScreen } from './ui/screens/DeviceScreen';
import { DiagnosticsScreen } from './ui/screens/DiagnosticsScreen';
import { EventLogScreen } from './ui/screens/EventLogScreen';
import { FirmwareManagerScreen } from './ui/screens/FirmwareManagerScreen';
import { LteMonitorScreen } from './ui/screens/LteMonitorScreen';
import { MoreScreen } from './ui/screens/MoreScreen';
import { NetworkScreen } from './ui/screens/NetworkScreen';
import { ResearchScreen } from './ui/screens/ResearchScreen';
import { RouterToolsScreen } from './ui/screens/RouterToolsScreen';
import { SettingsScreen } from './ui/screens/SettingsScreen';
import { SmsScreen } from './ui/screens/SmsScreen';
import { TrafficScreen } from './ui/screens/TrafficScreen';
import { WifiRepeaterScreen } from './ui/screens/WifiRepeaterScreen';
import { WifiScreen } from './ui/screens/WifiScreen';

type TopTab = 'dashboard' | 'network' | 'wifi' | 'traffic' | 'more';

const TOP_TABS: Array<{ id: TopTab; label: string; icon: React.ReactNode }> = [
  { id: 'dashboard', label: 'Главная', icon: <Home className="w-5 h-5" /> },
  { id: 'network', label: 'Сеть', icon: <Globe className="w-5 h-5" /> },
  { id: 'wifi', label: 'Wi-Fi', icon: <Wifi className="w-5 h-5" /> },
  { id: 'traffic', label: 'Трафик', icon: <BarChart3 className="w-5 h-5" /> },
  { id: 'more', label: 'Ещё', icon: <LayoutGrid className="w-5 h-5" /> },
];

const MORE_SECTION_ROUTES = new Set<string>([
  'more',
  'diagnostics',
  'device',
  'tools',
  'sms',
  'clients',
  'repeater',
  'lte_monitor',
  'firmware',
  'backup',
  'research',
  'eventlog',
  'settings',
]);

const SCREENS_WITH_OWN_BACK = new Set<string>([
  'device',
  'tools',
  'research',
  'diagnostics',
  'firmware',
  'backup',
]);

const ROUTE_TITLES: Record<string, string> = {
  lte_monitor: 'LTE-Монитор',
  clients: 'Подключённые клиенты',
  sms: 'SMS-сообщения',
  repeater: 'Wi-Fi репитер',
  eventlog: 'Журнал событий',
  settings: 'Настройки',
};

const RouterInspectorShell: React.FC = () => {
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
    showLoginDialog,
    setShowLoginDialog,
    setHostInput,
    setUsernameInput,
    setPasswordInput,
    setRememberCredentials,
    login,
    logout,
    clearSavedCredentials,
    toasts,
    dismissToast,
  } = useAppState();

  const cls = useThemeClass(palette);
  const [routeStack, setRouteStack] = useState<string[]>(['dashboard']);
  const currentRoute = routeStack[routeStack.length - 1] || 'dashboard';

  const navigate = useCallback((route: string) => {
    setRouteStack((prev) => {
      if (prev[prev.length - 1] === route) return prev;
      if (TOP_TABS.some((t) => t.id === route)) {
        return [route];
      }
      return [...prev.slice(-12), route];
    });
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }, []);

  const goBack = useCallback(() => {
    setRouteStack((prev) => {
      if (prev.length > 1) return prev.slice(0, -1);
      return ['more'];
    });
  }, []);

  const isAuth = snapshot.sessionInfo.state === AuthSessionState.AUTHENTICATED;
  const isConnected = snapshot.connectionState === ConnectionState.CONNECTED;

  const activeTopTab: TopTab = MORE_SECTION_ROUTES.has(currentRoute)
    ? 'more'
    : (TOP_TABS.find((t) => t.id === currentRoute)?.id ?? 'dashboard');

  const renderScreen = () => {
    switch (currentRoute) {
      case 'dashboard':
        return <DashboardScreen onNavigate={navigate} />;
      case 'network':
        return <NetworkScreen onNavigate={navigate} />;
      case 'wifi':
        return <WifiScreen onNavigate={navigate} />;
      case 'traffic':
        return <TrafficScreen />;
      case 'more':
        return <MoreScreen onNavigate={navigate} />;
      case 'device':
        return <DeviceScreen onBack={goBack} />;
      case 'tools':
        return <RouterToolsScreen onBack={goBack} />;
      case 'research':
        return <ResearchScreen onBack={goBack} />;
      case 'diagnostics':
        return <DiagnosticsScreen onBack={goBack} />;
      case 'firmware':
        return <FirmwareManagerScreen onBack={goBack} />;
      case 'backup':
        return <BackupScreen onBack={goBack} />;
      case 'lte_monitor':
        return <LteMonitorScreen />;
      case 'clients':
        return <ConnectedDevicesScreen onNavigate={navigate} />;
      case 'sms':
        return <SmsScreen />;
      case 'repeater':
        return <WifiRepeaterScreen />;
      case 'eventlog':
        return <EventLogScreen />;
      case 'settings':
        return <SettingsScreen onNavigate={navigate} />;
      default:
        return <DashboardScreen onNavigate={navigate} />;
    }
  };

  const isTopTab = TOP_TABS.some((t) => t.id === currentRoute);
  const needsOuterBackBar = !isTopTab && !SCREENS_WITH_OWN_BACK.has(currentRoute);

  return (
    <div
      className="min-h-screen text-white relative overflow-x-hidden"
      style={{
        background: `linear-gradient(180deg, ${palette.backdropTop} 0%, ${palette.background} 52%, ${palette.backdropBottom} 100%)`,
      }}
    >
      {/* Ambient Deep Tech Glows */}
      <div className="pointer-events-none fixed inset-0 overflow-hidden">
        <div
          className="absolute -top-28 -left-24 w-96 h-96 rounded-full blur-3xl opacity-20"
          style={{ background: '#2563EB' }}
        />
        <div
          className="absolute top-1/3 -right-28 w-96 h-96 rounded-full blur-3xl opacity-15"
          style={{ background: '#7C3AED' }}
        />
        <div
          className="absolute -bottom-32 left-1/3 w-80 h-80 rounded-full blur-3xl opacity-15"
          style={{ background: '#22D3EE' }}
        />
      </div>

      <div className="relative z-10 flex min-h-screen">
        {/* Desktop Sidebar */}
        <aside
          className={`hidden md:flex md:flex-col w-68 shrink-0 border-r ${cls.borderSubtle} ${cls.navBg} backdrop-blur-xl p-4 sticky top-0 h-screen`}
        >
          <div className="flex items-center gap-3 px-2 py-2 mb-4">
            <img
              src="/images/router_icon.jpg"
              alt="Huawei Router Inspector"
              className="w-10 h-10 rounded-xl object-cover border border-[#22D3EE]/50 shadow-lg"
            />
            <div className="min-w-0">
              <div className="font-display text-sm font-bold text-white leading-tight truncate">
                Huawei Inspector
              </div>
              <div className="text-[11px] font-mono-code text-[#22D3EE] truncate">
                {snapshot.targetHost || '192.168.8.1'}
              </div>
            </div>
          </div>

          <button
            type="button"
            onClick={() => setShowLoginDialog(true)}
            className={`mb-4 w-full rounded-2xl border px-3 py-2.5 text-left transition flex items-center justify-between gap-2 ${
              isAuth
                ? 'border-[#29D386]/45 bg-[#0E3328]/70 hover:brightness-110'
                : 'border-[#22D3EE]/45 bg-[#172C57]/75 hover:brightness-110'
            }`}
          >
            <div className="flex items-center gap-2 min-w-0">
              {isAuth ? (
                <ShieldCheck className="w-4 h-4 text-[#29D386] shrink-0" />
              ) : (
                <Lock className="w-4 h-4 text-[#22D3EE] shrink-0" />
              )}
              <div className="min-w-0">
                <div className="text-xs font-semibold text-white truncate">
                  {isAuth ? 'Админ подключён' : 'Войти как admin'}
                </div>
                <div className="text-[11px] text-[#98ACD0] truncate">
                  {isConnected ? snapshot.activeProtocolUsed || 'HiLink Online' : 'Гость / Пробный режим'}
                </div>
              </div>
            </div>
          </button>

          <nav className="space-y-1 flex-1 overflow-y-auto pr-1">
            {TOP_TABS.map((tab) => {
              const selected = activeTopTab === tab.id;
              return (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => navigate(tab.id)}
                  className={`w-full flex items-center gap-3 px-3 py-2.5 rounded-xl text-sm font-medium transition ${
                    selected
                      ? 'bg-[#172C57] text-[#22D3EE] border border-[#22D3EE]/45 font-semibold'
                      : 'text-[#98ACD0] hover:text-white hover:bg-white/5 border border-transparent'
                  }`}
                >
                  {tab.icon}
                  <span>{tab.label}</span>
                </button>
              );
            })}

            <div className="pt-4 pb-1 px-2 text-[10px] font-semibold uppercase tracking-wider text-[#6278A0]">
              Быстрый доступ
            </div>
            {[
              { route: 'lte_monitor', label: 'LTE-Монитор', icon: <Radio className="w-4 h-4" /> },
              { route: 'research', label: 'WebUI-Сканер', icon: <ScanSearch className="w-4 h-4" /> },
              { route: 'backup', label: 'NVRAM Бэкапы', icon: <Archive className="w-4 h-4" /> },
              { route: 'firmware', label: 'Прошивки', icon: <PackageCheck className="w-4 h-4" /> },
              { route: 'diagnostics', label: 'Диагностика API', icon: <Activity className="w-4 h-4" /> },
              { route: 'settings', label: 'Настройки', icon: <Settings className="w-4 h-4" /> },
            ].map((item) => {
              const selected = currentRoute === item.route;
              return (
                <button
                  key={item.route}
                  type="button"
                  onClick={() => navigate(item.route)}
                  className={`w-full flex items-center gap-2.5 px-3 py-2 rounded-xl text-xs font-medium transition ${
                    selected
                      ? 'bg-[#172C57] text-[#22D3EE] border border-[#22D3EE]/45'
                      : 'text-[#98ACD0] hover:text-white hover:bg-white/5 border border-transparent'
                  }`}
                >
                  {item.icon}
                  <span>{item.label}</span>
                </button>
              );
            })}
          </nav>

          <div className="pt-3 mt-2 border-t border-[#283768]/60 text-[11px] text-[#6278A0] px-1">
            Target: E5576-322 • HiLink SCRAM-SHA256
          </div>
        </aside>

        {/* Main Content */}
        <div className="flex-1 flex flex-col min-w-0">
          {/* Mobile Header */}
          <header
            className={`md:hidden sticky top-0 z-30 border-b ${cls.borderSubtle} ${cls.navBg} backdrop-blur-xl px-4 py-2.5 flex items-center justify-between gap-2`}
          >
            <div className="flex items-center gap-2.5 min-w-0">
              <img
                src="/images/router_icon.jpg"
                alt="Router"
                className="w-8 h-8 rounded-lg object-cover border border-[#22D3EE]/40 shrink-0"
              />
              <div className="min-w-0">
                <div className="font-display text-sm font-bold text-white truncate">
                  Huawei Router Inspector
                </div>
                <div className="text-[11px] font-mono-code text-[#22D3EE] truncate">
                  {snapshot.targetHost}
                </div>
              </div>
            </div>
            <button
              type="button"
              onClick={() => setShowLoginDialog(true)}
              className="px-3 py-1.5 rounded-xl text-xs font-semibold border transition shrink-0"
              style={{
                borderColor: isAuth ? `${BrandColors.success}66` : `${BrandColors.cyan}66`,
                backgroundColor: isAuth ? BrandColors.successContainer : BrandColors.blueMuted,
                color: isAuth ? BrandColors.success : BrandColors.cyan,
              }}
            >
              {isAuth ? 'Admin' : 'Войти'}
            </button>
          </header>

          <main className="flex-1 w-full max-w-4xl mx-auto px-4 py-4 pb-24 md:pb-8">
            {needsOuterBackBar && (
              <div className="flex items-center gap-3 mb-3">
                <button
                  type="button"
                  onClick={goBack}
                  className="p-2 rounded-xl border border-[#283768] bg-[#1A254D]/75 text-white hover:border-[#22D3EE]/50 transition"
                  aria-label="Назад"
                >
                  <ArrowLeft className="w-4 h-4" />
                </button>
                <span className="text-xs font-medium text-[#98ACD0]">
                  Назад к разделу • {ROUTE_TITLES[currentRoute] || currentRoute}
                </span>
              </div>
            )}

            {renderScreen()}
          </main>
        </div>
      </div>

      {/* Mobile Bottom Navigation */}
      <nav
        className={`md:hidden fixed bottom-0 inset-x-0 z-30 border-t ${cls.borderSubtle} ${cls.navBg} backdrop-blur-xl px-2 py-1.5`}
      >
        <div className="grid grid-cols-5 gap-1 max-w-lg mx-auto">
          {TOP_TABS.map((tab) => {
            const selected = activeTopTab === tab.id;
            return (
              <button
                key={tab.id}
                type="button"
                onClick={() => navigate(tab.id)}
                className={`flex flex-col items-center justify-center gap-0.5 py-1.5 rounded-xl transition ${
                  selected ? 'text-[#22D3EE] bg-[#172C57]/75' : 'text-[#98ACD0] hover:text-white'
                }`}
              >
                {tab.icon}
                <span className="text-[10px] font-medium leading-none">{tab.label}</span>
              </button>
            );
          })}
        </div>
      </nav>

      {/* Toasts */}
      {toasts.length > 0 && (
        <div className="fixed bottom-20 md:bottom-5 right-4 left-4 md:left-auto md:w-96 z-50 space-y-2 pointer-events-none">
          {toasts.map((t) => (
            <div
              key={t.id}
              className={`pointer-events-auto flex items-start justify-between gap-2 rounded-2xl border px-4 py-3 text-xs shadow-xl backdrop-blur-md ${
                t.isError
                  ? 'border-[#FF5F77]/60 bg-[#3B1824]/95 text-white'
                  : 'border-[#22D3EE]/50 bg-[#101C3D]/95 text-white'
              }`}
            >
              <span className="leading-relaxed">{t.message}</span>
              <button
                type="button"
                onClick={() => dismissToast(t.id)}
                className="text-[#98ACD0] hover:text-white shrink-0"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
          ))}
        </div>
      )}

      {/* Login Modal */}
      <RouterLoginDialog
        open={showLoginDialog}
        onDismiss={() => setShowLoginDialog(false)}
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
    </div>
  );
};

export const App: React.FC = () => (
  <AppStateProvider>
    <RouterInspectorShell />
  </AppStateProvider>
);

export default App;
