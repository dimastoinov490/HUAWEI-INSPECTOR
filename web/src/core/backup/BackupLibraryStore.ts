import { sha256HexBytes } from '../firmware/FirmwareAnalyzer';
import { type BackupEntry } from './BackupModels';

const BACKUP_META_KEY = 'huawei_inspector_backup_library_v1';
const MAX_PERSISTED_BYTES = 256 * 1024;
const memoryBlobs = new Map<string, Uint8Array>();

function toBase64(bytes: Uint8Array): string {
  let bin = '';
  for (let i = 0; i < bytes.byteLength; i++) {
    bin += String.fromCharCode(bytes[i]);
  }
  return btoa(bin);
}

function fromBase64(b64: string): Uint8Array | null {
  try {
    const bin = atob(b64);
    const out = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
    return out;
  } catch {
    return null;
  }
}

function sanitizeFileName(name: string): string {
  const cleaned = name
    .replace(/[\\/:*?"<>|\u0000-\u001f]/g, '_')
    .replace(/\.\./g, '_')
    .trim()
    .slice(0, 80);
  return cleaned || 'backup.bin';
}

export const BackupLibraryStore = {
  entries(): BackupEntry[] {
    try {
      const raw = localStorage.getItem(BACKUP_META_KEY);
      if (!raw) return [];
      const list = JSON.parse(raw) as BackupEntry[];
      return Array.isArray(list) ? list.sort((a, b) => b.importedAtMillis - a.importedAtMillis) : [];
    } catch {
      return [];
    }
  },

  async importBytes(
    fileName: string,
    bytes: Uint8Array,
    nowMillis = Date.now(),
    note: string | null = null
  ): Promise<BackupEntry | null> {
    if (bytes.byteLength === 0 || bytes.byteLength > 64 * 1024 * 1024) return null;
    const sha = await sha256HexBytes(bytes);
    const id = `${nowMillis}-${sha.slice(0, 8)}`;
    const entry: BackupEntry = {
      id,
      fileName: sanitizeFileName(fileName),
      sizeBytes: bytes.byteLength,
      sha256: sha,
      importedAtMillis: nowMillis,
      note,
    };

    memoryBlobs.set(id, bytes);
    if (bytes.byteLength <= MAX_PERSISTED_BYTES) {
      try {
        localStorage.setItem(`huawei_inspector_backup_blob_${id}`, toBase64(bytes));
      } catch {
        // ignore storage quota errors; memoryBlobs still holds it for this session
      }
    }

    const updated = [entry, ...this.entries().filter((e) => e.id !== id)].slice(0, 30);
    try {
      localStorage.setItem(BACKUP_META_KEY, JSON.stringify(updated));
    } catch {
      // ignore
    }
    return entry;
  },

  bytesOf(id: string): Uint8Array | null {
    const inMem = memoryBlobs.get(id);
    if (inMem) return inMem;
    try {
      const raw = localStorage.getItem(`huawei_inspector_backup_blob_${id}`);
      if (!raw) return null;
      const decoded = fromBase64(raw);
      if (decoded) memoryBlobs.set(id, decoded);
      return decoded;
    } catch {
      return null;
    }
  },

  delete(id: string): void {
    memoryBlobs.delete(id);
    try {
      localStorage.removeItem(`huawei_inspector_backup_blob_${id}`);
      const updated = this.entries().filter((e) => e.id !== id);
      localStorage.setItem(BACKUP_META_KEY, JSON.stringify(updated));
    } catch {
      // ignore
    }
  },
};
