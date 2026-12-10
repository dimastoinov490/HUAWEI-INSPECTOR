import React, { useEffect, useState } from 'react';
import {
  Activity,
  ArrowLeft,
  DownloadCloud,
  FileText,
  Globe,
  Play,
  RefreshCw,
  Shield,
  Terminal,
} from 'lucide-react';
import { type NetworkToolResult } from '../../core/models/controlModels';
import { AuthSessionState } from '../../core/models/diagnosticModels';
import { useAppState } from '../../state/AppStateContext';
import {
  FilterChip,
  InspectorCard,
  KeyValueRow,
  SectionHeader,
  SwitchToggle,
  useThemeClass,
} from '../components/InspectorUI';
import { BrandColors } from '../theme/palette';

const NAT_TYPES = [
  { value: '0', label: 'Symmetric NAT (0)' },
  { value: '1', label: 'Cone NAT (1)' },
];

export const RouterToolsScreen: React.FC<{ onBack: () => void }> = ({ onBack }) => {
  const {
    snapshot,
    controlState,
    palette,
    pingResult,
    tracerouteResult,
    oneKeyDiagResult,
    runPing,
    runTraceroute,
    runOneKeyDiag,
    setNatType,
    setSipAlg,
    setHttpsRemote,
    setDhcpEnabled,
    setFirewallEnabled,
    setDmzSettings,
    setUpnpEnabled,
    checkForUpdates,
    fetchAdvancedNetwork,
    fetchSystemLog,
  } = useAppState();

  const cls = useThemeClass(palette);
  const isAuth = snapshot.sessionInfo.state === AuthSessionState.AUTHENTICATED;

  const [targetHost, setTargetHost] = useState('8.8.8.8');
  const [dmzIp, setDmzIp] = useState(controlState.securityAndDhcp.dmzIpAddress || '192.168.8.100');

  useEffect(() => {
    if (controlState.securityAndDhcp.dmzIpAddress) {
      setDmzIp(controlState.securityAndDhcp.dmzIpAddress);
    }
  }, [controlState.securityAndDhcp.dmzIpAddress]);

  const renderToolResult = (res: NetworkToolResult | null) => {
    if (!res) return null;
    return (
      <div
        className={`mt-3 rounded-xl border p-3 text-xs space-y-1.5 ${
          res.success ? 'border-[#29D386]/40 bg-[#0E3328]/40' : 'border-[#FF5F77]/40 bg-[#3B1824]/40'
        }`}
      >
        <div className="font-semibold text-white">
          {res.toolName}: <span className={res.success ? 'text-[#29D386]' : 'text-[#FF5F77]'}>{res.summary}</span>
        </div>
        {res.fields.length > 0 && (
          <div className="space-y-0.5 pt-1 border-t border-white/10">
            {res.fields.map((f) => (
              <div key={f.key} className="flex justify-between gap-2 font-mono-code">
                <span className="text-[#98ACD0]">{f.key}</span>
                <span className="text-white text-right break-all">{f.value}</span>
              </div>
            ))}
          </div>
        )}
        {res.rawText && (
          <pre className="mt-2 p-2 rounded-lg bg-black/30 text-[11px] font-mono-code text-[#98ACD0] overflow-x-auto whitespace-pre-wrap">
            {res.rawText}
          </pre>
        )}
      </div>
    );
  };

  return (
    <div className="space-y-4">
      <div className="flex items-center gap-2.5">
        <button
          type="button"
          onClick={onBack}
          className="p-2.5 rounded-xl bg-[#1A254D]/80 border border-[#283768] text-white hover:border-[#22D3EE]/50"
        >
          <ArrowLeft className="w-4 h-4" />
        </button>
        <div>
          <h1 className="font-display text-2xl font-bold text-white">Инструменты и защита</h1>
          <p className="text-xs text-[#98ACD0]">
            NAT, SIP ALG, удалённый HTTPS, Ping, Traceroute, DHCP, Firewall, DMZ и обновление ПО
          </p>
        </div>
      </div>

      {/* Task 3: NAT Type, SIP ALG, HTTPS Remote */}
      <InspectorCard palette={palette} highlighted>
        <SectionHeader
          title="NAT, SIP ALG и удалённый доступ"
          subtitle="Прямое управление параметрами маршрутизации и защиты"
          icon={<Shield className="w-4 h-4" />}
          accentColor={BrandColors.purple}
        />

        <div className="space-y-4">
          <div>
            <div className="flex items-center justify-between gap-2 mb-1.5">
              <span className="text-sm font-medium text-white">Тип NAT (/api/security/nat)</span>
              <span className="font-mono-code text-xs text-[#22D3EE]">
                {controlState.natType === '0'
                  ? 'Symmetric (0)'
                  : controlState.natType === '1'
                    ? 'Cone (1)'
                    : controlState.natType || 'Не получено'}
              </span>
            </div>
            <div className="flex flex-wrap gap-2">
              {NAT_TYPES.map((t) => (
                <FilterChip
                  key={t.value}
                  selected={controlState.natType === t.value}
                  label={t.label}
                  accent={BrandColors.purple}
                  onClick={() => void setNatType(t.value)}
                />
              ))}
            </div>
          </div>

          <div className="pt-3 border-t border-[#283768]">
            <SwitchToggle
              checked={controlState.sipAlgEnabled ?? false}
              disabled={!isAuth || controlState.isBusy}
              onChange={(next) => void setSipAlg(next)}
              label="SIP ALG (/api/security/sip)"
              subtitle="Шлюз прикладного уровня для VoIP/SIP трафика"
            />
          </div>

          <div className="pt-3 border-t border-[#283768]">
            <SwitchToggle
              checked={controlState.httpsRemoteEnabled ?? false}
              disabled={!isAuth || controlState.isBusy}
              onChange={(next) => void setHttpsRemote(next)}
              label="Удалённый HTTPS-доступ (/api/security/https-remote)"
              subtitle="Доступ к панели управления по HTTPS со стороны WAN"
            />
          </div>
        </div>
      </InspectorCard>

      {/* Task 4: Online Update */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Онлайн-обновление прошивки"
          subtitle="POST /api/online-update/check-new-version + опрос /api/online-update/status"
          icon={<DownloadCloud className="w-4 h-4" />}
          accentColor={BrandColors.cyan}
        />
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="text-xs text-[#98ACD0] flex-1">
            {controlState.onlineUpdateStatus || 'Нажмите «Проверить обновления», чтобы опросить сервер FOTA роутера.'}
          </div>
          <button
            type="button"
            disabled={!isAuth || controlState.isBusy}
            onClick={() => void checkForUpdates()}
            className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-[#22D3EE] text-[#060A1F] text-xs font-bold disabled:opacity-45 shrink-0"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${controlState.isBusy ? 'animate-spin' : ''}`} />
            <span>Проверить обновления</span>
          </button>
        </div>
      </InspectorCard>

      {/* Network Diagnostics: Ping / Traceroute / OneKeyDiag */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Сетевая диагностика роутера"
          subtitle="Запуск Ping, Traceroute и встроенной самопроверки с самого роутера"
          icon={<Terminal className="w-4 h-4" />}
          accentColor={BrandColors.success}
        />
        <div className="flex flex-col sm:flex-row gap-2">
          <input
            type="text"
            value={targetHost}
            onChange={(e) => setTargetHost(e.target.value)}
            placeholder="8.8.8.8 или ya.ru"
            className={`flex-1 rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} px-3.5 py-2.5 text-sm font-mono-code text-white outline-none focus:border-[#22D3EE]`}
          />
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              disabled={!isAuth || controlState.isRunningTool || !targetHost.trim()}
              onClick={() => void runPing(targetHost.trim())}
              className="inline-flex items-center gap-1.5 px-3.5 py-2.5 rounded-xl bg-[#22D3EE] text-[#060A1F] text-xs font-bold disabled:opacity-45"
            >
              <Play className="w-3.5 h-3.5" />
              <span>Ping</span>
            </button>
            <button
              type="button"
              disabled={!isAuth || controlState.isRunningTool || !targetHost.trim()}
              onClick={() => void runTraceroute(targetHost.trim())}
              className="inline-flex items-center gap-1.5 px-3.5 py-2.5 rounded-xl bg-[#3B82F6] text-white text-xs font-bold disabled:opacity-45"
            >
              <Activity className="w-3.5 h-3.5" />
              <span>Traceroute</span>
            </button>
            <button
              type="button"
              disabled={!isAuth || controlState.isRunningTool}
              onClick={() => void runOneKeyDiag()}
              className="px-3.5 py-2.5 rounded-xl bg-[#1A254D] border border-[#283768] text-xs font-semibold text-white disabled:opacity-45"
            >
              1-Click Diag
            </button>
          </div>
        </div>
        {renderToolResult(pingResult)}
        {renderToolResult(tracerouteResult)}
        {renderToolResult(oneKeyDiagResult)}
      </InspectorCard>

      {/* DHCP, Firewall, DMZ, UPnP */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="DHCP, Firewall, DMZ и UPnP"
          subtitle="Базовые сетевые службы локальной сети"
          icon={<Globe className="w-4 h-4" />}
          accentColor={BrandColors.blue}
        />
        <div className="space-y-3">
          <SwitchToggle
            checked={controlState.securityAndDhcp.dhcpEnabled ?? false}
            disabled={!isAuth || controlState.isBusy}
            onChange={(next) => void setDhcpEnabled(next)}
            label="DHCP-сервер"
            subtitle={
              controlState.securityAndDhcp.dhcpStartIp
                ? `Пул: ${controlState.securityAndDhcp.dhcpStartIp} — ${controlState.securityAndDhcp.dhcpEndIp || '?'}`
                : undefined
            }
          />
          <SwitchToggle
            checked={controlState.securityAndDhcp.firewallEnabled ?? false}
            disabled={!isAuth || controlState.isBusy}
            onChange={(next) => void setFirewallEnabled(next)}
            label="Межсетевой экран (Firewall)"
          />
          <SwitchToggle
            checked={controlState.securityAndDhcp.upnpEnabled ?? false}
            disabled={!isAuth || controlState.isBusy}
            onChange={(next) => void setUpnpEnabled(next)}
            label="UPnP"
          />

          <div className="pt-2 border-t border-[#283768] space-y-2">
            <SwitchToggle
              checked={controlState.securityAndDhcp.dmzEnabled ?? false}
              disabled={!isAuth || controlState.isBusy}
              onChange={(next) => void setDmzSettings(next, dmzIp)}
              label="DMZ-узел"
            />
            <div className="flex items-center gap-2">
              <input
                type="text"
                value={dmzIp}
                onChange={(e) => setDmzIp(e.target.value)}
                placeholder="192.168.8.100"
                className={`flex-1 rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} px-3 py-2 text-xs font-mono-code text-white outline-none`}
              />
              <button
                type="button"
                disabled={!isAuth || controlState.isBusy || !dmzIp.trim()}
                onClick={() => void setDmzSettings(true, dmzIp.trim())}
                className="px-3.5 py-2 rounded-xl bg-[#1A254D] border border-[#283768] text-xs font-semibold text-[#22D3EE] disabled:opacity-45"
              >
                Применить DMZ IP
              </button>
            </div>
          </div>
        </div>
      </InspectorCard>

      {/* Advanced Network Inspection + System Log */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Расширенные разделы сети и системный журнал"
          subtitle="Чтение DDNS, Static DNS, проброса портов и /api/log/loginfo"
          icon={<FileText className="w-4 h-4" />}
          accentColor={BrandColors.warning}
        />
        <div className="flex flex-wrap gap-2 mb-3">
          <button
            type="button"
            disabled={!isAuth || controlState.isBusy}
            onClick={() => void fetchAdvancedNetwork()}
            className="px-3.5 py-2 rounded-xl bg-[#1A254D] border border-[#283768] text-xs font-semibold text-[#22D3EE] disabled:opacity-45"
          >
            Прочитать разделы сети
          </button>
          <button
            type="button"
            disabled={!isAuth || controlState.isBusy}
            onClick={() => void fetchSystemLog()}
            className="px-3.5 py-2 rounded-xl bg-[#1A254D] border border-[#283768] text-xs font-semibold text-white disabled:opacity-45"
          >
            Загрузить системный лог
          </button>
        </div>

        {controlState.advancedNetworkEntries.length > 0 && (
          <div className="space-y-2 mb-3">
            {controlState.advancedNetworkEntries.map((entry) => (
              <div
                key={entry.title}
                className={`rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} p-3`}
              >
                <div className="flex items-center justify-between mb-1">
                  <span className="text-xs font-bold text-white">{entry.title}</span>
                  <span className={`text-[11px] ${entry.supported ? 'text-[#29D386]' : 'text-[#6278A0]'}`}>
                    {entry.supported ? 'Доступно' : entry.message || 'Не поддерживается'}
                  </span>
                </div>
                {entry.values.map((v) => (
                  <KeyValueRow key={v.key} label={v.key} value={v.value} monospace />
                ))}
              </div>
            ))}
          </div>
        )}

        {controlState.systemLogContent && (
          <pre className="p-3 rounded-xl bg-black/40 border border-[#283768] text-[11px] font-mono-code text-[#98ACD0] max-h-60 overflow-auto whitespace-pre-wrap">
            {controlState.systemLogContent}
          </pre>
        )}
      </InspectorCard>
    </div>
  );
};
