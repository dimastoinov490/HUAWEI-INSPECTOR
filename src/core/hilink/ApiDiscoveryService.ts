import {
  ApiAvailabilityStatus,
  CapabilityStatus,
  type CapabilityEntry,
  type DiagnosticErrorEntry,
  type DiscoveredApiEndpoint,
  ProvenanceTag,
} from '../models/diagnosticModels';
import { HuaweiHiLinkClient, type HiLinkHttpResponse, isSuccessfulPayload } from './HuaweiHiLinkClient';
import { HuaweiPayloadParser, PayloadFormat } from './HuaweiPayloadParser';

interface ProbeTarget {
  path: string;
  category: string;
  name: string;
  requiresAuth: boolean;
}

const PROBE_TARGETS: ProbeTarget[] = [
  { path: '/api/device/basic_information', category: 'Устройство', name: 'Базовая информация', requiresAuth: false },
  { path: '/api/device/information', category: 'Устройство', name: 'Полная информация об устройстве', requiresAuth: true },
  { path: '/api/device/feature-switch', category: 'Устройство', name: 'Флаги функций устройства', requiresAuth: true },
  { path: '/api/global/module-switch', category: 'Система', name: 'Модули прошивки', requiresAuth: false },
  { path: '/api/monitoring/status', category: 'Сеть', name: 'Статус подключения и сигнала', requiresAuth: false },
  { path: '/api/monitoring/converged-status', category: 'Сеть', name: 'Сводный статус SIM/Сети', requiresAuth: false },
  { path: '/api/monitoring/traffic-statistics', category: 'Трафик', name: 'Текущая статистика трафика', requiresAuth: true },
  { path: '/api/monitoring/month_statistics', category: 'Трафик', name: 'Месячный трафик', requiresAuth: true },
  { path: '/api/monitoring/start_date', category: 'Трафик', name: 'Лимит и расчётный день', requiresAuth: true },
  { path: '/api/monitoring/get-statistic-by-day', category: 'Трафик', name: 'Трафик по дням', requiresAuth: true },
  { path: '/api/net/current-plmn', category: 'Сеть', name: 'Текущий оператор (PLMN)', requiresAuth: true },
  { path: '/api/net/net-mode', category: 'Сеть', name: 'Режим сети и LTE-бэнды', requiresAuth: true },
  { path: '/api/net/net-mode-list', category: 'Сеть', name: 'Список поддерживаемых режимов', requiresAuth: true },
  { path: '/api/dialup/mobile-dataswitch', category: 'Мобильные данные', name: 'Переключатель мобильных данных', requiresAuth: true },
  { path: '/api/dialup/profiles', category: 'Мобильные данные', name: 'Профили APN', requiresAuth: true },
  { path: '/api/dialup/connection', category: 'Мобильные данные', name: 'Соединение Dialup', requiresAuth: true },
  { path: '/api/dialup/connectmode', category: 'Мобильные данные', name: 'Автоподключение', requiresAuth: true },
  { path: '/api/device/signal', category: 'Радиосигнал', name: 'Детальный сигнал (RSRP/SINR)', requiresAuth: true },
  { path: '/api/net/signal-para', category: 'Радиосигнал', name: 'Параметры LTE-сигнала', requiresAuth: true },
  { path: '/api/wlan/basic-settings', category: 'Wi-Fi', name: 'Базовые настройки Wi-Fi', requiresAuth: true },
  { path: '/api/wlan/multi-basic-settings', category: 'Wi-Fi', name: 'Список SSID и пароли', requiresAuth: true },
  { path: '/api/wlan/multi-security-settings-ex', category: 'Wi-Fi', name: 'Канал и режим Wi-Fi', requiresAuth: true },
  { path: '/api/wlan/security-settings', category: 'Wi-Fi', name: 'Безопасность Wi-Fi', requiresAuth: true },
  { path: '/api/wlan/status-switch-settings', category: 'Wi-Fi', name: 'Переключатель радиомодуля Wi-Fi', requiresAuth: true },
  { path: '/api/wlan/host-list', category: 'Клиенты', name: 'Подключённые клиенты (host-list)', requiresAuth: true },
  { path: '/api/wlan/station-information', category: 'Wi-Fi репитер', name: 'Состояние Wi-Fi репитера', requiresAuth: true },
  { path: '/api/wlan/wps-switch', category: 'Wi-Fi', name: 'Настройки WPS', requiresAuth: true },
  { path: '/api/wlan/guesttime-setting', category: 'Wi-Fi', name: 'Таймер гостевого Wi-Fi', requiresAuth: true },
  { path: '/api/wlan/multi-macfilter-settings-ex', category: 'Безопасность Wi-Fi', name: 'MAC-фильтр', requiresAuth: true },
  { path: '/api/pin/status', category: 'SIM и PIN', name: 'Статус PIN-кода', requiresAuth: true },
  { path: '/api/pin/simlock', category: 'SIM и PIN', name: 'Статус SIM-Lock', requiresAuth: true },
  { path: '/api/sms/sms-count', category: 'SMS', name: 'Счётчик SMS', requiresAuth: true },
  { path: '/api/dhcp/settings', category: 'LAN/Безопасность', name: 'Настройки DHCP', requiresAuth: true },
  { path: '/api/security/firewall-switch', category: 'LAN/Безопасность', name: 'Межсетевой экран', requiresAuth: true },
  { path: '/api/security/dmz', category: 'LAN/Безопасность', name: 'DMZ', requiresAuth: true },
  { path: '/api/security/upnp', category: 'LAN/Безопасность', name: 'UPnP', requiresAuth: true },
  { path: '/api/diagnosis/time_reboot', category: 'Система', name: 'Автоперезагрузка', requiresAuth: true },
  { path: '/api/led/appctrlled', category: 'Устройство', name: 'Индикатор LED', requiresAuth: true },
  { path: '/api/security/nat', category: 'LAN/Безопасность', name: 'Режим NAT', requiresAuth: true },
  { path: '/api/security/sip', category: 'LAN/Безопасность', name: 'SIP ALG', requiresAuth: true },
  { path: '/api/security/https-remote', category: 'LAN/Безопасность', name: 'Удалённый HTTPS', requiresAuth: true },
];

export interface ApiDiscoveryResult {
  responsesByPath: Record<string, HiLinkHttpResponse>;
  discoveredEndpoints: DiscoveredApiEndpoint[];
  capabilityMatrix: CapabilityEntry[];
  errors: DiagnosticErrorEntry[];
}

export class ApiDiscoveryService {
  private readonly client: HuaweiHiLinkClient;

  constructor(client: HuaweiHiLinkClient) {
    this.client = client;
  }

  async discover(
    baseUrl: string,
    isAuthenticated: boolean,
    reloginProvider?: (() => Promise<boolean>) | null
  ): Promise<ApiDiscoveryResult> {
    const responsesByPath: Record<string, HiLinkHttpResponse> = {};
    const discoveredEndpoints: DiscoveredApiEndpoint[] = [];
    const capabilityMatrix: CapabilityEntry[] = [];
    const errors: DiagnosticErrorEntry[] = [];

    const targets = isAuthenticated
      ? PROBE_TARGETS
      : PROBE_TARGETS.filter((t) => !t.requiresAuth || t.path === '/api/device/information');

    // Run in controlled batches of 4 so we don't overwhelm the embedded router HTTP daemon
    const batchSize = 4;
    for (let i = 0; i < targets.length; i += batchSize) {
      const batch = targets.slice(i, i + batchSize);
      const results = await Promise.all(
        batch.map(async (target) => {
          const resp = await this.client.authorizedGet(baseUrl, target.path, {
            reloginProvider,
            timeoutMs: 8000,
          });
          return { target, resp };
        })
      );

      for (const { target, resp } of results) {
        responsesByPath[target.path] = resp;
        let status = ApiAvailabilityStatus.ERROR;
        let capStatus = CapabilityStatus.ERROR_DURING_CHECK;
        let note = '';

        if (!resp.reachable) {
          status = ApiAvailabilityStatus.ERROR;
          capStatus = CapabilityStatus.ERROR_DURING_CHECK;
          note = resp.errorMessage || 'Таймаут / нет ответа';
        } else if (resp.statusCode && resp.statusCode >= 300 && resp.statusCode < 400) {
          status = ApiAvailabilityStatus.REDIRECT_307;
          capStatus = CapabilityStatus.AUTH_REQUIRED;
          note = resp.redirectDiagnosis || `HTTP ${resp.statusCode}`;
        } else if (resp.statusCode === 404 || resp.endpointUnsupported || resp.apiError?.isUnsupportedApi) {
          status = ApiAvailabilityStatus.NOT_FOUND;
          capStatus = CapabilityStatus.NOT_SUPPORTED;
          note = resp.endpointUnsupported
            ? 'Код 100003 при активной сессии (не поддерживается прошивкой)'
            : 'Не опубликовано прошивкой (404 / 100002)';
        } else if (resp.statusCode === 401 || resp.apiError?.isAuthRequired || resp.apiError?.isSessionExpired) {
          status = ApiAvailabilityStatus.AUTH_REQUIRED;
          capStatus = CapabilityStatus.AUTH_REQUIRED;
          note = resp.apiError?.userMessage || 'Требуется вход администратора';
        } else if (resp.statusCode === 403) {
          status = ApiAvailabilityStatus.FORBIDDEN;
          capStatus = CapabilityStatus.AUTH_REQUIRED;
          note = 'HTTP 403 Запрещено';
        } else if (isSuccessfulPayload(resp)) {
          status = ApiAvailabilityStatus.AVAILABLE;
          capStatus = CapabilityStatus.CONFIRMED_SUPPORTED;
          note = 'Ответ получен';
        } else {
          note = resp.apiError?.userMessage || `HTTP ${resp.statusCode ?? '—'}`;
        }

        const fmt = HuaweiPayloadParser.detectFormat(resp.body);
        discoveredEndpoints.push({
          path: target.path,
          category: target.category,
          status,
          httpCode: resp.statusCode,
          format: fmt === PayloadFormat.EMPTY ? '—' : fmt,
          latencyMs: resp.latencyMs,
          note,
        });

        capabilityMatrix.push({
          name: target.name,
          category: target.category,
          endpointPath: target.path,
          status: capStatus,
          provenance:
            capStatus === CapabilityStatus.CONFIRMED_SUPPORTED
              ? ProvenanceTag.CONFIRMED_ON_ROUTER
              : ProvenanceTag.NOT_ESTABLISHED,
          details: note,
        });

        if (status === ApiAvailabilityStatus.ERROR && !resp.reachable) {
          errors.push({
            source: target.path,
            title: `Сбой опроса ${target.name}`,
            explanation: note,
          });
        }
      }
    }

    return { responsesByPath, discoveredEndpoints, capabilityMatrix, errors };
  }
}
