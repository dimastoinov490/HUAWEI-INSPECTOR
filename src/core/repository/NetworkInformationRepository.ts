import { type HiLinkHttpResponse, isSuccessfulPayload } from '../hilink/HuaweiHiLinkClient';
import { HuaweiPayloadParser } from '../hilink/HuaweiPayloadParser';
import {
  type MobileNetworkInfo,
  type MonitoringStatusInfo,
  type RadioSignalInfo,
} from '../models/diagnosticModels';

function pickIgnoreCase(map: Record<string, string>, ...keys: string[]): string | null {
  for (const k of keys) {
    const lower = k.toLowerCase();
    for (const [mk, mv] of Object.entries(map)) {
      if (mk.toLowerCase() === lower && mv.trim()) return mv.trim();
    }
  }
  return null;
}

function toIntOrNull(val: string | null | undefined): number | null {
  if (!val) return null;
  const n = Number(val.trim());
  return Number.isInteger(n) ? n : null;
}

function parseNumericInt(raw: string | null | undefined): number | null {
  if (!raw || !raw.trim()) return null;
  const match = /-?\d+/.exec(raw);
  if (!match) return null;
  const n = parseInt(match[0], 10);
  return Number.isFinite(n) ? n : null;
}

function parseNumericDouble(raw: string | null | undefined): number | null {
  if (!raw || !raw.trim()) return null;
  const match = /-?\d+(?:\.\d+)?/.exec(raw);
  if (!match) return null;
  const n = parseFloat(match[0]);
  return Number.isFinite(n) ? n : null;
}

function mapBatteryStatus(code: string | null | undefined): string | null {
  switch (code?.trim()) {
    case '0':
      return 'Разрядка (от батареи)';
    case '1':
      return 'Зарядка';
    case '2':
      return 'Без батареи (от сети)';
    case '3':
      return 'Полный заряд';
    case '-1':
      return 'Низкий заряд';
    case undefined:
    case null:
      return null;
    default:
      return `Статус ${code}`;
  }
}

function mapConnectionStatus(code: string | null | undefined): string | null {
  const trimmed = code?.trim();
  switch (trimmed) {
    case '900':
      return 'Подключение…';
    case '901':
      return 'Подключено';
    case '902':
      return 'Отключено';
    case '903':
      return 'Отключение…';
    case undefined:
      return null;
    default: {
      const errorCodes = new Set([
        '2', '3', '5', '8', '20', '21', '23', '27', '28', '29', '30', '31', '32', '33',
        '65538', '65539', '65567', '65568', '131073', '131074', '131076', '131078',
      ]);
      if (errorCodes.has(trimmed)) return `Ошибка подключения (${trimmed})`;
      return `Код состояния: ${trimmed}`;
    }
  }
}

function mapSimStatus(code: string): string {
  switch (code.trim()) {
    case '1':
      return 'SIM-карта установлена';
    case '0':
    case '255':
      return 'Отсутствует';
    case '2':
      return 'Недействительна';
    case '3':
      return 'Роуминг ограничен';
    case '4':
      return 'Требуется PIN-код';
    case '5':
      return 'Требуется PUK-код';
    case '240':
      return 'Только экстренные вызовы';
    default:
      return `Код SIM: ${code}`;
  }
}

function mapPinState(simState: string, pinTimes: string | undefined): string {
  const s = simState.trim();
  const base =
    s === '257' || s === '1'
      ? 'PIN не требуется (готов)'
      : s === '260'
        ? 'Требуется ввод PIN'
        : s === '261'
          ? 'Требуется PUK'
          : s === '255'
            ? 'SIM не обнаружена'
            : `Состояние PIN: ${simState}`;
  return pinTimes && s === '260' ? `${base} (попыток: ${pinTimes})` : base;
}

function mapNetworkType(code: string): string {
  switch (code.trim()) {
    case '0':
      return 'Нет сети';
    case '1':
      return '2G (GSM)';
    case '2':
      return '2G (GPRS)';
    case '3':
      return '2G (EDGE)';
    case '4':
      return '3G (WCDMA)';
    case '5':
      return '3G (HSDPA)';
    case '6':
      return '3G (HSUPA)';
    case '7':
      return '3G (HSPA)';
    case '8':
      return '3G (TD-SCDMA)';
    case '9':
    case '45':
    case '64':
      return '3G (HSPA+)';
    case '10':
      return 'EV-DO rev.0';
    case '11':
      return 'EV-DO rev.A';
    case '12':
      return 'EV-DO rev.B';
    case '13':
      return '1xRTT';
    case '14':
      return 'UMB';
    case '15':
      return '1xEVDV';
    case '16':
      return '3xRTT';
    case '17':
      return '3G (HSPA+ 64QAM)';
    case '18':
      return '3G (HSPA+ MIMO)';
    case '19':
    case '101':
      return '4G / LTE';
    case '41':
      return '3G (UMTS)';
    case '44':
      return '3G (HSPA)';
    case '46':
    case '65':
      return '3G (DC-HSPA+)';
    case '1011':
      return '4G+ (LTE-A)';
    case '111':
      return '5G NR';
    default:
      return `Тип сети (${code})`;
  }
}

function mapNetworkMode(code: string): string {
  switch (code.trim()) {
    case '00':
    case '030201':
      return 'Авто (4G/3G/2G)';
    case '01':
      return 'Только 2G (GSM)';
    case '02':
      return 'Только 3G (WCDMA)';
    case '03':
      return 'Только 4G (LTE)';
    case '0302':
      return '4G / 3G';
    case '0201':
      return '3G / 2G';
    default:
      return `Режим (${code})`;
  }
}

function classifyRsrpQuality(rsrp: number): string {
  if (rsrp >= -80) return `Отличный (${rsrp} дБм)`;
  if (rsrp >= -90) return `Хороший (${rsrp} дБм)`;
  if (rsrp >= -100) return `Средний (${rsrp} дБм)`;
  return `Слабый (${rsrp} дБм)`;
}

export const NetworkInformationRepository = {
  parseMonitoringStatus(responses: Record<string, HiLinkHttpResponse>): MonitoringStatusInfo {
    const statusResp = isSuccessfulPayload(responses['/api/monitoring/status'])
      ? responses['/api/monitoring/status']
      : null;
    if (!statusResp) return { available: false };
    const m = HuaweiPayloadParser.parseFlatFields(statusResp.body);
    if (Object.keys(m).length === 0) return { available: false };

    const connCode = pickIgnoreCase(m, 'ConnectionStatus');
    const batteryStatusRaw = pickIgnoreCase(m, 'BatteryStatus');
    const flyRaw = pickIgnoreCase(m, 'FlyMode');

    return {
      available: true,
      connectionStatusCode: connCode,
      connectionStatusText: mapConnectionStatus(connCode),
      signalIcon: toIntOrNull(pickIgnoreCase(m, 'SignalIcon')),
      signalStrength: pickIgnoreCase(m, 'SignalStrength'),
      maxSignal: toIntOrNull(pickIgnoreCase(m, 'maxsignal', 'maxSignal')),
      currentNetworkType: pickIgnoreCase(m, 'CurrentNetworkType'),
      currentNetworkTypeEx: pickIgnoreCase(m, 'CurrentNetworkTypeEx'),
      currentServiceDomain: pickIgnoreCase(m, 'CurrentServiceDomain'),
      currentSysmode: pickIgnoreCase(m, 'CurrentSysmode'),
      simStatus: pickIgnoreCase(m, 'SimStatus'),
      simlockStatus: pickIgnoreCase(m, 'simlockStatus', 'SimlockStatus'),
      roamingStatus: pickIgnoreCase(m, 'RoamingStatus'),
      flyMode: flyRaw === '1' || flyRaw === 'true' ? true : flyRaw === '0' || flyRaw === 'false' ? false : null,
      currentWifiUser: toIntOrNull(pickIgnoreCase(m, 'CurrentWifiUser')),
      totalWifiUser: toIntOrNull(pickIgnoreCase(m, 'TotalWifiUser')),
      uptimeSeconds: toIntOrNull(pickIgnoreCase(m, 'uptime', 'Uptime')),
      batteryLevel: toIntOrNull(pickIgnoreCase(m, 'BatteryLevel')),
      batteryPercent: toIntOrNull(pickIgnoreCase(m, 'BatteryPercent')),
      batteryStatusCode: batteryStatusRaw,
      batteryStatusText: mapBatteryStatus(batteryStatusRaw),
      wanIpAddress: pickIgnoreCase(m, 'WanIPAddress'),
      wanIpv6Address: pickIgnoreCase(m, 'WanIPv6Address'),
      defaultGateway: pickIgnoreCase(m, 'DefaultGateway'),
      dnsServers: pickIgnoreCase(m, 'DnsServers'),
      primaryDns: pickIgnoreCase(m, 'PrimaryDns'),
      secondaryDns: pickIgnoreCase(m, 'SecondaryDns'),
      msisdn: pickIgnoreCase(m, 'Msisdn'),
      wanAccessType: pickIgnoreCase(m, 'WanAccessType'),
      wifiConnectionStatus: pickIgnoreCase(m, 'WifiConnectionStatus'),
    };
  },

  parseMobileNetworkInfo(
    responses: Record<string, HiLinkHttpResponse>,
    isAuthenticated: boolean
  ): MobileNetworkInfo {
    const getOk = (p: string) =>
      isSuccessfulPayload(responses[p]) ? responses[p] : null;

    const statusResp = getOk('/api/monitoring/status');
    const plmnResp = getOk('/api/net/current-plmn');
    const modeResp = getOk('/api/net/net-mode');
    const netResp = getOk('/api/net/network');
    const convergedResp = getOk('/api/monitoring/converged-status');
    const pinResp = getOk('/api/pin/status');
    const simlockResp = getOk('/api/pin/simlock');
    const dialupResp = getOk('/api/dialup/connection');
    const dataswitchResp = getOk('/api/dialup/mobile-dataswitch');
    const profilesResp = getOk('/api/dialup/profiles');

    if (!statusResp && !plmnResp && !modeResp && !netResp && !convergedResp) {
      return {
        available: false,
        sourceNotes: [],
        apnProfiles: [],
        accessList: [],
        unavailableReason: !isAuthenticated
          ? 'Выполните вход для получения данных мобильной сети'
          : 'Интерфейсы мобильной сети не вернули данных',
      };
    }

    const mon = this.parseMonitoringStatus(responses);
    const statusMap = HuaweiPayloadParser.parseFlatFields(statusResp?.body);
    const plmnMap = HuaweiPayloadParser.parseFlatFields(plmnResp?.body);
    const modeMap = HuaweiPayloadParser.parseFlatFields(modeResp?.body);
    const netMap = HuaweiPayloadParser.parseFlatFields(netResp?.body);
    const convMap = HuaweiPayloadParser.parseFlatFields(convergedResp?.body);
    const pinMap = HuaweiPayloadParser.parseFlatFields(pinResp?.body);
    const simlockMap = HuaweiPayloadParser.parseFlatFields(simlockResp?.body);
    const dialupMap = HuaweiPayloadParser.parseFlatFields(dialupResp?.body);
    const dataswitchMap = HuaweiPayloadParser.parseFlatFields(dataswitchResp?.body);
    const profilesMapList = profilesResp
      ? HuaweiPayloadParser.parseXmlRepeatedBlocks(profilesResp.body, 'Profile')
      : [];

    const connCode = mon.connectionStatusCode || convMap['ConnectionStatus'] || null;
    const connectionStatus = mapConnectionStatus(connCode);
    const internetConnected =
      connCode === '901' ? true : connCode === '902' || connCode === '903' ? false : null;

    const operatorName =
      plmnMap['FullName']?.trim() || plmnMap['ShortName']?.trim() || null;
    const numericRaw = plmnMap['Numeric']?.trim();
    const numeric = numericRaw && numericRaw.length >= 5 && /^\d+$/.test(numericRaw) ? numericRaw : null;
    const mcc = numeric ? numeric.slice(0, 3) : null;
    const mnc = numeric ? numeric.slice(3) : null;

    const netTypeCode =
      (mon.currentNetworkTypeEx && mon.currentNetworkTypeEx !== '0'
        ? mon.currentNetworkTypeEx
        : null) ||
      mon.currentNetworkType ||
      netMap['NetworkType']?.trim() ||
      null;
    const networkType = netTypeCode ? mapNetworkType(netTypeCode) : null;

    const monSim = mon.simStatus?.trim() || null;
    const pinSimState = pinMap['SimState']?.trim() || null;
    const convSimState = convMap['SimState']?.trim() || null;
    const pinSaysAbsent = pinSimState === '255' && !monSim && !convSimState;
    const simCode = monSim || convSimState || pinSimState;
    const simStatus =
      monSim === '0' || convSimState === '0' || pinSaysAbsent
        ? 'SIM-карта не установлена'
        : monSim === '4'
          ? 'Требуется PIN-код'
          : monSim === '5'
            ? 'Требуется PUK-код'
            : monSim === '1'
              ? 'SIM-карта установлена'
              : simCode
                ? mapSimStatus(simCode)
                : null;

    const simLockCode =
      mon.simlockStatus || simlockMap['SimLockEnable'] || simlockMap['simlockStatus'] || null;
    const simLockStatus =
      simLockCode?.trim() === '0'
        ? 'Разблокирована'
        : simLockCode?.trim() === '1'
          ? 'Заблокирована (SIM-lock)'
          : simLockCode
            ? `Код: ${simLockCode}`
            : null;

    const pinStatus = pinMap['SimState']
      ? mapPinState(pinMap['SimState'], pinMap['SimPinTimes'])
      : null;

    const roamingCode = mon.roamingStatus || dialupMap['RoamAutoConnectEnable'] || null;
    const roamingStatus =
      roamingCode === '0' ? 'Домашняя сеть' : roamingCode === '1' ? 'Роуминг' : null;

    const plmnStateCode = plmnMap['State'];
    const svcStatus = statusMap['ServiceStatus'];
    const registrationState =
      simStatus === 'SIM-карта не установлена' || svcStatus === '1'
        ? 'Нет SIM-карты / только экстренные'
        : plmnStateCode === '0' &&
            (svcStatus === '2' || connCode === '901' || Boolean(operatorName) || Boolean(mcc))
          ? 'Зарегистрирован в сети'
          : plmnStateCode === '1'
            ? 'Доступна / поиск сети'
            : connCode === '901'
              ? 'Подключён к сети оператора'
              : svcStatus === '2'
                ? 'В сети (сервис активен)'
                : svcStatus === '0'
                  ? 'Нет сервиса'
                  : null;

    const dsVal = dataswitchMap['dataswitch'] || dataswitchMap['DataSwitch'];
    const mobileDataSwitch =
      dsVal === '1' || dsVal === 'true' ? true : dsVal === '0' || dsVal === 'false' ? false : null;

    const apnProfiles = profilesMapList
      .map((p) => p['Name'] || p['ProfileName'] || p['Apn'] || '')
      .filter((s) => s.trim().length > 0);

    const accessRaw =
      modeMap['AccessList'] || modeMap['accessList'] || netMap['AccessList'] || netMap['accessList'] || '';
    const accessList = accessRaw
      .split(/[,\s]+/)
      .map((s) => s.trim())
      .filter(Boolean);

    const modeRaw = modeMap['NetworkMode'] || netMap['NetworkMode'];
    const networkMode = modeRaw ? mapNetworkMode(modeRaw) : null;
    const signalBars = mon.signalIcon ?? null;
    const maxSignalBars = mon.maxSignal ?? (signalBars !== null ? 5 : null);

    const serviceDomain =
      mon.currentServiceDomain === '0'
        ? 'Нет сервиса'
        : mon.currentServiceDomain === '1'
          ? 'Только CS'
          : mon.currentServiceDomain === '2'
            ? 'Только PS'
            : mon.currentServiceDomain === '3'
              ? 'CS + PS'
              : mon.currentServiceDomain === '4'
                ? 'CS поиск'
                : mon.currentServiceDomain ?? null;

    const sysMode =
      mon.currentSysmode === '0'
        ? 'Нет сервиса'
        : mon.currentSysmode === '2'
          ? 'CDMA'
          : mon.currentSysmode === '3'
            ? 'GSM/GPRS'
            : mon.currentSysmode === '4'
              ? 'HDR'
              : mon.currentSysmode === '5'
                ? 'WCDMA'
                : mon.currentSysmode === '7'
                  ? 'LTE'
                  : mon.currentSysmode === '8'
                    ? 'NR (5G)'
                    : mon.currentSysmode
                      ? `Sysmode ${mon.currentSysmode}`
                      : null;

    const sourceNotes = [
      statusResp ? '/api/monitoring/status' : null,
      plmnResp ? '/api/net/current-plmn' : null,
      modeResp ? '/api/net/net-mode' : null,
      netResp ? '/api/net/network' : null,
      convergedResp ? '/api/monitoring/converged-status' : null,
      pinResp ? '/api/pin/status' : null,
      simlockResp ? '/api/pin/simlock' : null,
    ].filter(Boolean) as string[];

    return {
      available: true,
      connectionStatus,
      internetConnected,
      operatorName,
      mcc,
      mnc,
      networkType,
      registrationState,
      serviceDomain,
      sysMode,
      simStatus,
      simLockStatus,
      pinStatus,
      roamingStatus,
      flyMode: mon.flyMode,
      networkMode,
      wanIpAddress: mon.wanIpAddress,
      wanIpv6Address: mon.wanIpv6Address,
      defaultGateway: mon.defaultGateway,
      primaryDns: mon.primaryDns,
      secondaryDns: mon.secondaryDns,
      dnsServers: mon.dnsServers,
      wanAccessType: mon.wanAccessType,
      signalBars,
      maxSignalBars,
      signalStrengthRaw: mon.signalStrength,
      uptimeSeconds: mon.uptimeSeconds,
      batteryPercent: mon.batteryPercent,
      batteryLevel: mon.batteryLevel,
      batteryStatusText: mon.batteryStatusText,
      sourceNotes,
      wifiConnectionStatus: mon.wifiConnectionStatus,
      mobileDataSwitch,
      apnProfiles,
      accessList,
    };
  },

  parseRadioSignalInfo(
    responses: Record<string, HiLinkHttpResponse>,
    isAuthenticated: boolean
  ): RadioSignalInfo {
    const signalResp = isSuccessfulPayload(responses['/api/device/signal'])
      ? responses['/api/device/signal']
      : null;
    const paraResp = isSuccessfulPayload(responses['/api/net/signal-para'])
      ? responses['/api/net/signal-para']
      : null;
    const statusResp = isSuccessfulPayload(responses['/api/monitoring/status'])
      ? responses['/api/monitoring/status']
      : null;
    const statusMap = HuaweiPayloadParser.parseFlatFields(statusResp?.body);

    if (!signalResp && !paraResp) {
      const fallbackBars = toIntOrNull(pickIgnoreCase(statusMap, 'SignalIcon'));
      const fallbackMax = toIntOrNull(pickIgnoreCase(statusMap, 'maxsignal', 'maxSignal')) ?? 5;
      const fallbackStrength = pickIgnoreCase(statusMap, 'SignalStrength');
      if (fallbackBars !== null || fallbackStrength !== null) {
        return {
          available: true,
          signalLevelText: fallbackBars !== null ? `${fallbackBars} / ${fallbackMax}` : null,
          mode: pickIgnoreCase(statusMap, 'CurrentNetworkType'),
        };
      }
      return {
        available: false,
        unavailableReason: !isAuthenticated
          ? 'Требуется вход администратора для проверки радиопараметров'
          : 'Прошивка не отдаёт RSRP/RSRQ/SINR: /api/device/signal и /api/net/signal-para не подтверждены, а /api/monitoring/status не вернул SignalIcon',
      };
    }

    const sigMap = HuaweiPayloadParser.parseFlatFields(signalResp?.body);
    const paraMap = HuaweiPayloadParser.parseFlatFields(paraResp?.body);
    const merged = { ...paraMap, ...sigMap };

    const rssiRaw = merged['rssi']?.trim() || null;
    const rsrpRaw = merged['rsrp']?.trim() || null;
    const rsrqRaw = merged['rsrq']?.trim() || null;
    const sinrRaw = merged['sinr']?.trim() || null;

    const rssiDbm = parseNumericInt(rssiRaw);
    const rsrpDbm = parseNumericInt(rsrpRaw);
    const rsrqDb = parseNumericDouble(rsrqRaw);
    const sinrDb = parseNumericDouble(sinrRaw);

    const signalBars = toIntOrNull(pickIgnoreCase(statusMap, 'SignalIcon'));
    const maxBars = toIntOrNull(pickIgnoreCase(statusMap, 'maxsignal', 'maxSignal')) ?? 5;
    const signalLevelText =
      signalBars !== null
        ? `${signalBars} / ${maxBars}`
        : rsrpDbm !== null
          ? classifyRsrpQuality(rsrpDbm)
          : null;

    const bandRaw = merged['band']?.trim() || null;
    const lteBand = bandRaw
      ? /^b/i.test(bandRaw)
        ? bandRaw.toUpperCase()
        : `Band ${bandRaw}`
      : null;

    const earfcn =
      merged['earfcn']?.trim() ||
      [
        merged['dl_earfcn']?.trim() ? `DL:${merged['dl_earfcn'].trim()}` : null,
        merged['ul_earfcn']?.trim() ? `UL:${merged['ul_earfcn'].trim()}` : null,
      ]
        .filter(Boolean)
        .join(' / ') ||
      null;

    const frequencyInfo =
      [
        merged['dlfrequency']?.trim() ? `DL ${merged['dlfrequency'].trim()}` : null,
        merged['ulfrequency']?.trim() ? `UL ${merged['ulfrequency'].trim()}` : null,
      ]
        .filter(Boolean)
        .join(' • ') || null;

    const bandwidth =
      [
        merged['dlbandwidth']?.trim() ? `DL ${merged['dlbandwidth'].trim()}` : null,
        merged['ulbandwidth']?.trim() ? `UL ${merged['ulbandwidth'].trim()}` : null,
      ]
        .filter(Boolean)
        .join(' / ') || null;

    const plmnMap = HuaweiPayloadParser.parseFlatFields(
      isSuccessfulPayload(responses['/api/net/current-plmn'])
        ? responses['/api/net/current-plmn'].body
        : null
    );
    const tac = pickIgnoreCase(merged, 'tac') || pickIgnoreCase(plmnMap, 'tac');
    const lac = pickIgnoreCase(merged, 'lac') || pickIgnoreCase(plmnMap, 'lac');

    return {
      available: true,
      rssiDbm,
      rssiRaw,
      rsrpDbm,
      rsrpRaw,
      rsrqDb,
      rsrqRaw,
      sinrDb,
      sinrRaw,
      signalLevelText,
      lteBand,
      channelNumber: merged['ch']?.trim() || merged['arfcn']?.trim() || null,
      cellId: merged['cell_id']?.trim() || null,
      pci: merged['pci']?.trim() || null,
      tac,
      lac,
      earfcn,
      frequencyInfo,
      bandwidth,
      mode: merged['mode']?.trim() || null,
    };
  },
};
