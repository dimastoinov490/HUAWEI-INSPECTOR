import { type HiLinkHttpResponse, isSuccessfulPayload } from '../hilink/HuaweiHiLinkClient';
import { HuaweiPayloadParser } from '../hilink/HuaweiPayloadParser';
import { type DailyTrafficEntry, type TrafficStatsInfo } from '../models/diagnosticModels';

function numOrNull(val: string | undefined): number | null {
  if (!val) return null;
  const n = Number(val.trim());
  return Number.isFinite(n) ? n : null;
}

function parseDailyEntries(byDayBody?: string | null, threeDaysBody?: string | null): DailyTrafficEntry[] {
  const rawBlocks: Array<Record<string, string>> = [];
  for (const body of [byDayBody, threeDaysBody]) {
    if (!body) continue;
    rawBlocks.push(...HuaweiPayloadParser.parseXmlRepeatedBlocks(body, 'Day'));
    rawBlocks.push(...HuaweiPayloadParser.parseXmlRepeatedBlocks(body, 'Statistic'));
    rawBlocks.push(
      ...HuaweiPayloadParser.parseJsonObjectArray(body, ['Days', 'days', 'statistics', 'list'])
    );
  }
  const seen = new Set<string>();
  const out: DailyTrafficEntry[] = [];
  for (const map of rawBlocks) {
    const date = map['Date'] || map['date'] || map['Day'] || map['day'];
    if (!date || seen.has(date)) continue;
    seen.add(date);
    const dl = numOrNull(map['Download'] || map['download'] || map['Rx'] || map['rx']) ?? 0;
    const ul = numOrNull(map['Upload'] || map['upload'] || map['Tx'] || map['tx']) ?? 0;
    out.push({ dateLabel: date, downloadBytes: dl, uploadBytes: ul });
  }
  return out;
}

export const TrafficRepository = {
  parseTrafficStats(
    responses: Record<string, HiLinkHttpResponse>,
    mobileConnectionStatus: string | null | undefined,
    isAuthenticated: boolean
  ): TrafficStatsInfo {
    const okBody = (p: string) => (isSuccessfulPayload(responses[p]) ? responses[p].body : null);
    const tBody = okBody('/api/monitoring/traffic-statistics');
    const mBody = okBody('/api/monitoring/month_statistics');
    const sBody = okBody('/api/monitoring/start_date');
    const threeBody = okBody('/api/monitoring/statistics_3days');
    const byDayBody = okBody('/api/monitoring/get-statistic-by-day');

    if (!tBody && !mBody && !sBody && !threeBody && !byDayBody) {
      return {
        available: false,
        dailyHistory: [],
        mobileConnectionState: mobileConnectionStatus ?? null,
        unavailableReason: !isAuthenticated
          ? 'Выполните вход для просмотра статистики трафика'
          : 'Статистика трафика не поддерживается или недоступна',
      };
    }

    const tMap = HuaweiPayloadParser.parseFlatFields(tBody);
    const mMap = HuaweiPayloadParser.parseFlatFields(mBody);
    const sMap = HuaweiPayloadParser.parseFlatFields(sBody);
    const dailyHistory = parseDailyEntries(byDayBody, threeBody);

    const turnOffRaw =
      sMap['turnoffdataswitch'] ||
      sMap['TurnOffDataSwitch'] ||
      tMap['turnoffdataswitch'] ||
      tMap['TurnOffDataSwitch'] ||
      mMap['turnoffdataswitch'] ||
      mMap['TurnOffDataSwitch'];

    const turnOffDataSwitch =
      turnOffRaw === '1' || turnOffRaw === 'true'
        ? true
        : turnOffRaw === '0' || turnOffRaw === 'false'
          ? false
          : null;

    return {
      available: true,
      currentDownloadRateBytesPerSec: numOrNull(tMap['CurrentDownloadRate']),
      currentUploadRateBytesPerSec: numOrNull(tMap['CurrentUploadRate']),
      currentDownloadBytes: numOrNull(tMap['CurrentDownload']),
      currentUploadBytes: numOrNull(tMap['CurrentUpload']),
      totalDownloadBytes: numOrNull(tMap['TotalDownload']),
      totalUploadBytes: numOrNull(tMap['TotalUpload']),
      currentConnectSeconds: numOrNull(tMap['CurrentConnectTime']),
      totalConnectSeconds: numOrNull(tMap['TotalConnectTime']),
      monthDownloadBytes: numOrNull(mMap['CurrentMonthDownload']),
      monthUploadBytes: numOrNull(mMap['CurrentMonthUpload']),
      dayUsedBytes: numOrNull(mMap['CurrentDayUsed']) ?? numOrNull(mMap['DayUsed']),
      monthStartDate: sMap['StartDay']?.trim() || sMap['start_date']?.trim() || null,
      dataLimitBytes: numOrNull(sMap['DataLimit']),
      monthThresholdBytes: numOrNull(sMap['MonthThreshold']),
      turnOffDataSwitch,
      dailyHistory,
      mobileConnectionState: mobileConnectionStatus ?? null,
    };
  },
};
