import { type HiLinkHttpResponse } from '../hilink/HuaweiHiLinkClient';
import { HuaweiPayloadParser } from '../hilink/HuaweiPayloadParser';
import {
  type PlmnOperatorEntry,
  type RouterActionResult,
  type SmsMessageItem,
  type WifiRepeaterNetwork,
} from '../models/controlModels';

export const HiLinkControlParsers = {
  parseFlag(value: string | null | undefined): boolean | null {
    switch (value?.trim().toLowerCase()) {
      case '1':
      case 'true':
      case 'on':
      case 'yes':
        return true;
      case '0':
      case 'false':
      case 'off':
      case 'no':
        return false;
      default:
        return null;
    }
  },

  isWriteOk(resp: HiLinkHttpResponse): boolean {
    if (!resp.reachable || !resp.statusCode || resp.statusCode < 200 || resp.statusCode >= 300 || resp.apiError) {
      return false;
    }
    const body = (resp.body || '').trim();
    return body === '' || /ok/i.test(body);
  },

  evaluateWriteResponse(resp: HiLinkHttpResponse, successMsg: string): RouterActionResult {
    if (!resp.reachable) {
      return { success: false, message: resp.errorMessage || 'Роутер недоступен' };
    }
    if (resp.apiError) {
      let contextNote = '';
      if (resp.apiError.code === '100003') {
        contextNote = '. Код 100003: нет прав или прошивка не принимает этот метод записи';
      } else if (resp.apiError.code === '125003') {
        contextNote = '. Код 125003: устаревший CSRF-токен или сессия; повторите после входа';
      }
      const codeSuffix = resp.apiError.code ? ` (код ${resp.apiError.code})` : '';
      return {
        success: false,
        message: `${resp.apiError.userMessage}${contextNote}${codeSuffix}`,
      };
    }
    if (resp.statusCode && resp.statusCode >= 300 && resp.statusCode < 400) {
      return {
        success: false,
        message: resp.redirectDiagnosis || `Сессия истекла (HTTP ${resp.statusCode})`,
      };
    }
    if (!resp.statusCode || resp.statusCode < 200 || resp.statusCode >= 300) {
      return {
        success: false,
        message: `Роутер отклонил запрос (HTTP ${resp.statusCode ?? '—'})`,
      };
    }
    const parsedErr = HuaweiPayloadParser.extractApiError(resp.body);
    if (parsedErr) {
      return {
        success: false,
        message: `${parsedErr.userMessage} (код ${parsedErr.code})`,
      };
    }
    return { success: true, message: successMsg };
  },

  parsePlmnList(body: string | null | undefined): PlmnOperatorEntry[] {
    let blocks = HuaweiPayloadParser.parseXmlRepeatedBlocks(body, 'Network');
    if (blocks.length === 0) {
      blocks = HuaweiPayloadParser.parseJsonObjectArray(body, ['Networks', 'Network', 'networks']);
    }
    const result: PlmnOperatorEntry[] = [];
    for (const m of blocks) {
      const numeric = (m['Numeric'] || '').trim();
      const fullName = (m['FullName'] || '').trim();
      const shortName = (m['ShortName'] || '').trim();
      if (!numeric && !fullName && !shortName) continue;
      const stateCode = (m['State'] || '').trim();
      const stateLabel =
        stateCode === '1'
          ? 'Доступен'
          : stateCode === '2'
            ? 'Текущий'
            : stateCode === '3'
              ? 'Запрещён'
              : 'Неизвестно';
      const ratCode = (m['Rat'] || '').trim();
      const ratLabel =
        ratCode === '0'
          ? '2G (GSM)'
          : ratCode === '2'
            ? '3G (UMTS)'
            : ratCode === '7'
              ? '4G (LTE)'
              : ratCode || 'Авто';
      result.push({
        index: m['Index']?.trim() || null,
        stateCode,
        stateLabel,
        fullName: fullName || shortName || numeric,
        shortName: shortName || fullName || numeric,
        numeric,
        ratCode,
        ratLabel,
      });
    }
    return result;
  },

  parseWifiNetworks(body: string | null | undefined): WifiRepeaterNetwork[] {
    let blocks = HuaweiPayloadParser.parseXmlRepeatedBlocks(body, 'AP');
    if (blocks.length === 0) {
      blocks = HuaweiPayloadParser.parseXmlRepeatedBlocks(body, 'WifiProfile');
    }
    if (blocks.length === 0) {
      blocks = HuaweiPayloadParser.parseJsonObjectArray(body, ['APs', 'AP', 'Profiles']);
    }
    const result: WifiRepeaterNetwork[] = [];
    for (const m of blocks) {
      const ssid = (m['WifiSsid'] || m['Ssid'] || m['SSID'] || '').trim();
      if (!ssid) continue;
      result.push({
        ssid,
        mac: (m['WifiMac'] || m['Bssid'] || m['Mac'])?.trim() || null,
        securityMode: (m['WifiAuthmode'] || m['SecurityMode'] || m['AuthMode'])?.trim() || null,
        signalStrength: (m['SignalStrength'] || m['Signal'] || m['Rssi'] || m['RSSI'])?.trim() || null,
        channel: (m['WifiChannel'] || m['Channel'])?.trim() || null,
        isConnected: this.parseFlag(m['WifiStatus'] || m['Status']) === true,
      });
    }
    return result;
  },

  parseSmsMessages(body: string | null | undefined, boxType: number): SmsMessageItem[] {
    let blocks = HuaweiPayloadParser.parseXmlRepeatedBlocks(body, 'Message');
    if (blocks.length === 0) {
      blocks = HuaweiPayloadParser.parseJsonObjectArray(body, ['Messages', 'Message']);
    }
    const out: SmsMessageItem[] = [];
    for (const m of blocks) {
      const index = (m['Index'] || '').trim();
      if (!index) continue;
      const boxRaw = Number(m['BoxType']?.trim());
      out.push({
        index,
        phone: m['Phone']?.trim() || 'Неизвестно',
        content: m['Content']?.trim() || '',
        date: m['Date']?.trim() || '',
        unread: m['Smstat']?.trim() === '0',
        boxType: Number.isFinite(boxRaw) ? boxRaw : boxType,
      });
    }
    return out;
  },

  parseMacFilterModeLabel(modeCode: string | null | undefined): string {
    switch (modeCode?.trim()) {
      case '0':
        return 'Отключён';
      case '1':
        return 'Белый список (разрешить)';
      case '2':
        return 'Чёрный список (заблокировать)';
      case undefined:
      case null:
        return 'Не определено';
      default:
        return `Режим ${modeCode}`;
    }
  },

  extractMacAddresses(body: string | null | undefined, flat: Record<string, string>): string[] {
    const out = new Set<string>();
    for (const [k, v] of Object.entries(flat)) {
      if (k.toLowerCase().includes('mac') && v.includes(':')) {
        out.add(v.trim().toUpperCase());
      }
    }
    const hosts = HuaweiPayloadParser.parseXmlRepeatedBlocks(body, 'Host');
    for (const h of hosts) {
      const mac = h['MacAddress']?.trim().toUpperCase();
      if (mac && mac.includes(':')) out.add(mac);
    }
    return Array.from(out);
  },
};
