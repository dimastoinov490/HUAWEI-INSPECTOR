import React, { useMemo, useState } from 'react';
import {
  Archive,
  Bug,
  ClipboardCopy,
  Cpu,
  History,
  MessageSquare,
  PackageCheck,
  Radio,
  RadioTower,
  ScanSearch,
  Search,
  Settings,
  Users,
  Wrench,
} from 'lucide-react';
import { useAppState } from '../../state/AppStateContext';
import { InspectorCard, SettingsRow, useThemeClass } from '../components/InspectorUI';
import { BrandColors } from '../theme/palette';

interface QuickLinkItem {
  title: string;
  subtitle: string;
  route: string;
  keywords: string;
}

const QUICK_LINKS: QuickLinkItem[] = [
  { title: 'Wi-Fi репитер', subtitle: 'Сканирование и подключение к внешней сети', route: 'repeater', keywords: 'repeater репитер мост wifi bridge' },
  { title: 'Подключённые клиенты', subtitle: 'Список устройств, MAC-адреса и история входов', route: 'clients', keywords: 'клиенты устройства lan host mac' },
  { title: 'LTE-Монитор', subtitle: 'RSRP, RSRQ, SINR, Cell ID и история сигнала', route: 'lte_monitor', keywords: 'lte сигнал вышка сота rsrp sinr band' },
  { title: 'SMS-сообщения', subtitle: 'Входящие, исходящие и отправка SMS', route: 'sms', keywords: 'sms смс сообщения' },
  { title: 'Устройство и питание', subtitle: 'LED-индикатор, автоперезагрузка, IMEI, PIN, пароль', route: 'device', keywords: 'device устройство led перезагрузка питание pin imei' },
  { title: 'Инструменты и защита', subtitle: 'NAT, SIP ALG, HTTPS Remote, Ping, Traceroute, DHCP, DMZ, обновление', route: 'tools', keywords: 'tools инструменты nat sip alg https ping traceroute dmz dhcp upnp update' },
  { title: 'Резервные копии (NVRAM)', subtitle: 'Библиотека копий, анализ контейнера, энтропия и сравнение', route: 'backup', keywords: 'backup nvram резервная копия бэкап дамп' },
  { title: 'Менеджер прошивок', subtitle: 'Разбор Balong BIN, CRC разделов и сравнение версий', route: 'firmware', keywords: 'firmware прошивка bin balong crc' },
  { title: 'Сканер WebUI (Research)', subtitle: 'Полный обход JS/HTML и /api/ с экспортом отчёта и ZIP', route: 'research', keywords: 'research scanner сканер webui zip экспорт' },
  { title: 'Диагностика API', subtitle: '13 шагов HiLink, матрица возможностей и эндпоинты', route: 'diagnostics', keywords: 'diagnostics диагностика api hilink матрица' },
  { title: 'Журнал событий', subtitle: 'Трассировка запросов, ошибок и сессии авторизации', route: 'eventlog', keywords: 'event log журнал событий ошибки' },
  { title: 'Настройки приложения', subtitle: 'IP роутера, протокол, автообновление и тема', route: 'settings', keywords: 'settings настройки тема интервал вход пароль' },
];

export const MoreScreen: React.FC<{ onNavigate: (route: string) => void }> = ({ onNavigate }) => {
  const { snapshot, controlState, palette, copyText, buildTextReport } = useAppState();
  const cls = useThemeClass(palette);
  const [query, setQuery] = useState('');

  const unreadSms = controlState.smsInbox.filter((m) => m.unread).length;

  const filteredLinks = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return [];
    return QUICK_LINKS.filter(
      (item) =>
        item.title.toLowerCase().includes(q) ||
        item.subtitle.toLowerCase().includes(q) ||
        item.keywords.toLowerCase().includes(q)
    );
  }, [query]);

  return (
    <div className="space-y-4">
      <div>
        <h1 className="font-display text-2xl font-bold text-white">Ещё и инструменты</h1>
        <p className="text-xs text-[#98ACD0]">
          Расширенное управление роутером, анализ прошивок, NVRAM и WebUI-сканер
        </p>
      </div>

      {/* Quick Search */}
      <div className="relative">
        <Search className="w-4 h-4 text-[#98ACD0] absolute left-3.5 top-1/2 -translate-y-1/2 pointer-events-none" />
        <input
          type="text"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder="Быстрый поиск функции (например, NVRAM, NAT, Band, WebUI)…"
          className={`w-full rounded-2xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} pl-10 pr-4 py-3 text-sm text-white outline-none focus:border-[#22D3EE] transition`}
        />
      </div>

      {query.trim().length > 0 ? (
        <InspectorCard palette={palette}>
          {filteredLinks.length === 0 ? (
            <p className="text-sm text-[#98ACD0] text-center py-4">Ничего не найдено по запросу «{query}»</p>
          ) : (
            <div className="space-y-2">
              {filteredLinks.map((item) => (
                <SettingsRow
                  key={item.route}
                  title={item.title}
                  subtitle={item.subtitle}
                  icon={<Search className="w-4 h-4" />}
                  onClick={() => onNavigate(item.route)}
                  palette={palette}
                />
              ))}
            </div>
          )}
        </InspectorCard>
      ) : (
        <>
          <InspectorCard palette={palette}>
            <div className="text-xs font-semibold uppercase tracking-wider text-[#6278A0] mb-2.5">
              Сеть, клиенты и радиомониторинг
            </div>
            <div className="space-y-2">
              <SettingsRow
                title="Wi-Fi репитер"
                subtitle="Подключение к внешней точке доступа"
                icon={<RadioTower className="w-4 h-4" />}
                accentColor={BrandColors.cyan}
                onClick={() => onNavigate('repeater')}
                palette={palette}
              />
              <SettingsRow
                title="Подключённые клиенты"
                subtitle="MAC-адреса, IP, история появлений и отключений"
                icon={<Users className="w-4 h-4" />}
                accentColor={BrandColors.blue}
                rightText={String(snapshot.wifiInfo.connectedClientsCount ?? snapshot.wifiInfo.clients.length)}
                onClick={() => onNavigate('clients')}
                palette={palette}
              />
              <SettingsRow
                title="LTE-Монитор сигнала"
                subtitle="Графики RSRP/RSRQ/SINR и смена базовых станций"
                icon={<Radio className="w-4 h-4" />}
                accentColor={BrandColors.success}
                onClick={() => onNavigate('lte_monitor')}
                palette={palette}
              />
            </div>
          </InspectorCard>

          <InspectorCard palette={palette}>
            <div className="text-xs font-semibold uppercase tracking-wider text-[#6278A0] mb-2.5">
              Устройство и сообщения
            </div>
            <div className="space-y-2">
              <SettingsRow
                title="SMS-сообщения"
                subtitle="Входящие, отправленные и отправка новых SMS"
                icon={<MessageSquare className="w-4 h-4" />}
                accentColor={BrandColors.success}
                badgeCount={unreadSms}
                onClick={() => onNavigate('sms')}
                palette={palette}
              />
              <SettingsRow
                title="Устройство и питание"
                subtitle="LED-индикатор, автоперезагрузка, PIN SIM, пароль админа"
                icon={<Cpu className="w-4 h-4" />}
                accentColor={BrandColors.purple}
                onClick={() => onNavigate('device')}
                palette={palette}
              />
            </div>
          </InspectorCard>

          <InspectorCard palette={palette}>
            <div className="text-xs font-semibold uppercase tracking-wider text-[#6278A0] mb-2.5">
              Инструменты, прошивки, NVRAM и WebUI-сканер
            </div>
            <div className="space-y-2">
              <SettingsRow
                title="Инструменты и защита"
                subtitle="NAT, SIP ALG, HTTPS Remote, Ping, Traceroute, DHCP, DMZ, обновления"
                icon={<Wrench className="w-4 h-4" />}
                accentColor={BrandColors.warning}
                onClick={() => onNavigate('tools')}
                palette={palette}
              />
              <SettingsRow
                title="Резервные копии (NVRAM)"
                subtitle="Анализ контейнера, энтропии, TLV-структур и сравнение копий"
                icon={<Archive className="w-4 h-4" />}
                accentColor={BrandColors.cyan}
                onClick={() => onNavigate('backup')}
                palette={palette}
              />
              <SettingsRow
                title="Менеджер прошивок"
                subtitle="Проверка Balong BIN, CRC разделов и совместимости с E5576-322"
                icon={<PackageCheck className="w-4 h-4" />}
                accentColor={BrandColors.blue}
                onClick={() => onNavigate('firmware')}
                palette={palette}
              />
              <SettingsRow
                title="Сканер WebUI (Research)"
                subtitle="Полный обход маршрутов, классификация и экспорт ZIP-пакета"
                icon={<ScanSearch className="w-4 h-4" />}
                accentColor={BrandColors.purple}
                onClick={() => onNavigate('research')}
                palette={palette}
              />
              <SettingsRow
                title="Диагностика HiLink API"
                subtitle="13 шагов пайплайна, матрица возможностей и заголовки"
                icon={<Bug className="w-4 h-4" />}
                accentColor={BrandColors.cyan}
                onClick={() => onNavigate('diagnostics')}
                palette={palette}
              />
              <SettingsRow
                title="Журнал событий"
                subtitle="Логи запросов API и трассировка авторизации"
                icon={<History className="w-4 h-4" />}
                accentColor={BrandColors.textSecondary}
                onClick={() => onNavigate('eventlog')}
                palette={palette}
              />
            </div>
          </InspectorCard>

          <InspectorCard palette={palette}>
            <div className="space-y-2">
              <SettingsRow
                title="Настройки приложения"
                subtitle="IP-адрес роутера, протокол HTTP/HTTPS, автообновление, тема"
                icon={<Settings className="w-4 h-4" />}
                accentColor={BrandColors.cyan}
                onClick={() => onNavigate('settings')}
                palette={palette}
              />
              <SettingsRow
                title="Копировать отчёт"
                subtitle="Сводка диагностики, телеметрии и шагов в буфер обмена"
                icon={<ClipboardCopy className="w-4 h-4" />}
                accentColor={BrandColors.success}
                onClick={() => copyText('Отчёт', buildTextReport())}
                palette={palette}
              />
            </div>
          </InspectorCard>
        </>
      )}
    </div>
  );
};
