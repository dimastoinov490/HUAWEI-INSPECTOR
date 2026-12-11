import React from 'react';
import { Copy, History, RefreshCw, Shield, Trash2, Users } from 'lucide-react';
import {
  CLIENT_EVENT_LABELS,
  ClientState,
  clientEntryLabel,
  clientEntryStateLabel,
} from '../../core/monitor/ClientMonitor';
import { useAppState } from '../../state/AppStateContext';
import { InspectorCard, MetricTile, SectionHeader, StatusPill } from '../components/InspectorUI';
import { BrandColors } from '../theme/palette';

export const ConnectedDevicesScreen: React.FC<{ onNavigate: (route: string) => void }> = ({ onNavigate }) => {
  const {
    snapshot,
    palette,
    clientUpdate,
    clientEvents,
    refreshTelemetryOnly,
    clearClientMonitor,
    copyText,
  } = useAppState();

  const knownClients = clientUpdate?.knownClients ?? [];
  const activeCount = clientUpdate
    ? clientUpdate.activeClients.length
    : snapshot.wifiInfo.connectedClientsCount ?? snapshot.wifiInfo.clients.length;
  const inactiveCount = knownClients.filter((c) => c.state === ClientState.INACTIVE).length;
  const unknownCount = clientUpdate?.unknownClients.length ?? 0;

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h1 className="font-display text-2xl font-bold text-white">Подключённые клиенты</h1>
          <p className="text-xs text-[#98ACD0]">
            Устройства в локальной сети, статусы подключения и история появлений
          </p>
        </div>
        <div className="flex gap-2">
          <button
            type="button"
            onClick={() => void refreshTelemetryOnly()}
            className="px-3.5 py-2 rounded-xl bg-[#22D3EE] text-[#060A1F] text-xs font-semibold hover:brightness-110 flex items-center gap-1.5"
          >
            <RefreshCw className="w-3.5 h-3.5" />
            <span>Обновить</span>
          </button>
          <button
            type="button"
            onClick={() => onNavigate('wifi')}
            className="px-3 py-2 rounded-xl border border-[#283768] text-xs font-medium text-white hover:bg-white/5 flex items-center gap-1.5"
          >
            <Shield className="w-3.5 h-3.5 text-[#22D3EE]" />
            <span>MAC-фильтр</span>
          </button>
        </div>
      </div>

      <div className="grid grid-cols-3 gap-2.5">
        <MetricTile
          label="Активных"
          value={String(activeCount)}
          valueColor={BrandColors.success}
          monospace
          palette={palette}
        />
        <MetricTile
          label="Отключено"
          value={String(inactiveCount)}
          valueColor="#98ACD0"
          monospace
          palette={palette}
        />
        <MetricTile
          label="Неизвестно"
          value={String(unknownCount)}
          valueColor={BrandColors.warning}
          monospace
          palette={palette}
        />
      </div>

      {/* Known / Current Clients */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Список устройств"
          subtitle={clientUpdate?.sourceNote || 'По данным /api/wlan/host-list и station-information'}
          icon={<Users className="w-4 h-4" />}
          accentColor={BrandColors.blue}
          rightSlot={
            knownClients.length > 0 ? (
              <button
                type="button"
                onClick={clearClientMonitor}
                className="px-2.5 py-1.5 rounded-lg text-xs text-[#FF5F77] hover:bg-[#3B1824] flex items-center gap-1"
              >
                <Trash2 className="w-3.5 h-3.5" />
                <span>Сбросить</span>
              </button>
            ) : undefined
          }
        />

        {knownClients.length === 0 && snapshot.wifiInfo.clients.length === 0 ? (
          <p className="text-xs text-[#98ACD0]">
            Роутер не вернул активных клиентов или требуется вход администратора для доступа к списку хостов.
          </p>
        ) : knownClients.length > 0 ? (
          <div className="space-y-2">
            {knownClients.map((client) => {
              const isActive = client.state === ClientState.ACTIVE;
              const isInactive = client.state === ClientState.INACTIVE;
              const pillColor = isActive
                ? BrandColors.success
                : isInactive
                  ? '#98ACD0'
                  : BrandColors.warning;
              const pillBg = isActive ? '#0F362B' : isInactive ? '#1A254D' : '#362811';
              return (
                <div
                  key={client.mac}
                  className="rounded-xl border border-[#283768] bg-[#1A254D]/60 p-3 flex flex-wrap items-center justify-between gap-2"
                >
                  <div className="min-w-0 space-y-0.5">
                    <div className="text-sm font-semibold text-white truncate">
                      {clientEntryLabel(client)}
                    </div>
                    <div className="text-xs font-mono-code text-[#22D3EE]">
                      {client.ipAddress || 'IP не указан'} • {client.mac}
                    </div>
                    <div className="text-[11px] text-[#98ACD0]">
                      {clientEntryStateLabel(client)}
                      {client.connectionType ? ` • ${client.connectionType}` : ''}
                    </div>
                  </div>
                  <div className="flex items-center gap-2">
                    <StatusPill
                      text={
                        isActive ? 'Онлайн' : isInactive ? 'Офлайн' : 'Неизвестно'
                      }
                      color={pillColor}
                      containerColor={pillBg}
                    />
                    <button
                      type="button"
                      onClick={() => copyText('MAC-адрес', client.mac)}
                      title="Скопировать MAC"
                      className="p-2 rounded-lg border border-[#283768] text-[#98ACD0] hover:text-white hover:border-[#22D3EE]/50"
                    >
                      <Copy className="w-3.5 h-3.5" />
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        ) : (
          <div className="space-y-2">
            {snapshot.wifiInfo.clients.map((c, idx) => (
              <div
                key={`${c.macAddress || idx}`}
                className="rounded-xl border border-[#283768] bg-[#1A254D]/60 p-3 flex items-center justify-between gap-2"
              >
                <div className="min-w-0">
                  <div className="text-sm font-semibold text-white truncate">
                    {c.hostName || 'Устройство без имени'}
                  </div>
                  <div className="text-xs font-mono-code text-[#22D3EE]">
                    {c.ipAddress || '—'} • {c.macAddress || '—'}
                  </div>
                </div>
                {c.macAddress && (
                  <button
                    type="button"
                    onClick={() => copyText('MAC-адрес', c.macAddress!)}
                    className="p-2 rounded-lg border border-[#283768] text-[#98ACD0] hover:text-white"
                  >
                    <Copy className="w-3.5 h-3.5" />
                  </button>
                )}
              </div>
            ))}
          </div>
        )}
      </InspectorCard>

      {/* Client Events */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Журнал подключений"
          subtitle={`Зафиксировано переходов: ${clientEvents.length}`}
          icon={<History className="w-4 h-4" />}
          accentColor={BrandColors.purple}
        />
        {clientEvents.length === 0 ? (
          <p className="text-xs text-[#98ACD0]">Пока нет событий появления или отключения устройств.</p>
        ) : (
          <div className="space-y-2 max-h-64 overflow-y-auto pr-1">
            {[...clientEvents].reverse().slice(0, 50).map((ev, idx) => (
              <div
                key={`${ev.timestampMillis}-${ev.mac}-${idx}`}
                className="flex items-center justify-between gap-2 rounded-xl border border-[#283768] bg-[#1A254D]/55 px-3 py-2 text-xs"
              >
                <div className="min-w-0">
                  <div className="font-semibold text-white">
                    {CLIENT_EVENT_LABELS[ev.type]}: {ev.label}
                  </div>
                  <div className="font-mono-code text-[#98ACD0]">{ev.mac}</div>
                </div>
                <span className="text-[11px] font-mono-code text-[#6278A0] shrink-0">
                  {new Date(ev.timestampMillis).toLocaleTimeString('ru-RU')}
                </span>
              </div>
            ))}
          </div>
        )}
      </InspectorCard>
    </div>
  );
};
