import {
  type FirmwareAnalysisResult,
  type FirmwareHistoryEntry,
} from './FirmwareModels';

const FIRMWARE_HISTORY_KEY = 'huawei_inspector_firmware_history_v1';
const MAX_ENTRIES = 50;

export const FirmwareHistoryStore = {
  load(): FirmwareHistoryEntry[] {
    try {
      const raw = localStorage.getItem(FIRMWARE_HISTORY_KEY);
      if (!raw) return [];
      const parsed = JSON.parse(raw) as FirmwareHistoryEntry[];
      return Array.isArray(parsed) ? parsed.sort((a, b) => b.checkedAtMillis - a.checkedAtMillis) : [];
    } catch {
      return [];
    }
  },

  record(result: FirmwareAnalysisResult, checkedAtMillis = Date.now()): FirmwareHistoryEntry[] {
    const current = this.load();
    const nextId = current.reduce((max, e) => Math.max(max, e.id), 0) + 1;
    const entry: FirmwareHistoryEntry = {
      id: nextId,
      fileName: result.file.fileName,
      sizeBytes: result.file.sizeBytes,
      sha256: result.file.sha256,
      firmwareVersion: result.packageInfo?.firmwareVersion ?? null,
      platform: result.packageInfo?.platform ?? null,
      verdict: result.verdict,
      checkedAtMillis,
      status: result.status,
    };
    const updated = [entry, ...current].slice(0, MAX_ENTRIES);
    try {
      localStorage.setItem(FIRMWARE_HISTORY_KEY, JSON.stringify(updated));
    } catch {
      // ignore storage errors
    }
    return updated;
  },

  clear(): void {
    try {
      localStorage.removeItem(FIRMWARE_HISTORY_KEY);
    } catch {
      // ignore
    }
  },
};
