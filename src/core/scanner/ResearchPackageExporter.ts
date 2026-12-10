import JSZip from 'jszip';
import { AuthMaterialFilter } from './AuthMaterialFilter';
import {
  type CollectedResource,
  type NetworkLogEntry,
  type ResearchReport,
  ResearchStatus,
  researchReportToJson,
  researchReportToText,
  type SkippedResource,
} from './ResearchModels';

export interface ResearchExportInput {
  report: ResearchReport;
  rawResources: Record<string, CollectedResource>;
  networkLog: NetworkLogEntry[];
  deviceInfo: Record<string, string>;
  skippedResources: SkippedResource[];
}

export interface FileRecord {
  path: string;
  storedBytes: number;
  storedSha256: string;
  originalBytes: number | null;
  originalSha256: string | null;
  truncated: boolean;
  source: string | null;
  requestPath: string | null;
  httpStatus: number | null;
}

export interface ResearchExportResult {
  fileName: string;
  blob: Blob | null;
  fileCount: number;
  totalBytes: number;
  errors: string[];
  skippedCount: number;
  verified: boolean;
  complete: boolean;
  incompleteReasons: string[];
  succeeded: boolean;
}

interface StoredEntry {
  bytes: Uint8Array;
  record: FileRecord;
  sourceKey: string | null;
}

interface ManifestFileMeta {
  path: string;
  size: number;
  sha256: string;
}

const MAX_RESOURCE_BYTES = 2 * 1024 * 1024;
const MAX_PACKAGE_BYTES = 64 * 1024 * 1024;
const MANIFEST_PATH = 'research-package/manifest.json';
const SKIPPED_PATH = 'research-package/skipped/skipped-resources.json';
const CHECKSUM_PATH = 'research-package/checksums/sha256.txt';
const DEVICE_KEYS = new Set(['model', 'manufacturer', 'firmware', 'webUiVersion', 'baseUrl', 'targetHost']);

const utf8Encoder = new TextEncoder();
const utf8DecoderStrict = new TextDecoder('utf-8', { fatal: true });

async function sha256Hex(bytes: Uint8Array): Promise<string> {
  const copy = new Uint8Array(bytes.byteLength);
  copy.set(bytes);
  const digest = await crypto.subtle.digest('SHA-256', copy.buffer);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

function decodeUtf8Strict(bytes: Uint8Array): string | null {
  try {
    return utf8DecoderStrict.decode(bytes);
  } catch {
    return null;
  }
}

function normalizeArchivePath(path: string): string | null {
  if (!path.trim() || path.startsWith('/') || path.startsWith('\\') || /^[A-Za-z]:/.test(path) || path.includes('%')) {
    return null;
  }
  const parts = path.replace(/\\/g, '/').split('/');
  if (parts.some((p) => !p.trim() || p === '.' || p === '..' || p.includes('\u0000'))) {
    return null;
  }
  return parts.join('/');
}

function webuiKindDir(path: string): string {
  const ext = (path.split('.').pop() || '').toLowerCase();
  if (ext === 'html' || ext === 'htm') return 'html';
  if (ext === 'js') return 'js';
  if (ext === 'css') return 'css';
  if (ext === 'xml') return 'xml';
  if (ext === 'json') return 'json';
  return 'other';
}

function sectionForPath(path: string): string {
  const p = path.toLowerCase();
  if (p.includes('sms')) return 'sms';
  if (p.includes('wlan') || p.includes('wifi')) return 'wifi';
  if (p.includes('traffic') || p.includes('monitoring')) return 'traffic';
  if (p.includes('device') || p.includes('information')) return 'device';
  if (p.includes('system') || p.includes('user') || p.includes('webserver')) return 'system';
  if (p.includes('net') || p.includes('dialup') || p.includes('plmn')) return 'network';
  return 'other';
}

function redactJsonValue(val: unknown): string {
  if (val === null || val === undefined) return 'null';
  if (typeof val === 'string') {
    return JSON.stringify(AuthMaterialFilter.redactAuthentication(val));
  }
  return JSON.stringify(val);
}

function buildDeviceJson(input: ResearchExportInput): string {
  const merged: Record<string, string> = { ...input.deviceInfo };
  for (const [k, v] of Object.entries(input.report.context)) {
    if (DEVICE_KEYS.has(k)) merged[k] = v;
  }
  const sorted: Record<string, string> = {};
  for (const k of Object.keys(merged).sort()) {
    sorted[k] = AuthMaterialFilter.redactAuthentication(merged[k]);
  }
  return JSON.stringify(sorted, null, 2);
}

function buildNetworkLogJson(log: NetworkLogEntry[]): string {
  const rows = log.map((e) => {
    const safeHeaders: Record<string, string> = {};
    for (const k of Object.keys(e.safeHeaders).sort()) {
      safeHeaders[k] = AuthMaterialFilter.redactHeader(k, e.safeHeaders[k]);
    }
    return {
      url: AuthMaterialFilter.redactAuthentication(e.url),
      method: e.method,
      requestTimeMillis: e.requestTimeMillis,
      safeHeaders,
      requestParamsRedacted: AuthMaterialFilter.redactAuthentication(e.requestParamsRedacted),
      httpStatus: e.httpStatus ?? null,
      apiErrorCode: e.apiErrorCode ?? null,
      latencyMs: e.latencyMs,
      error: e.error ? AuthMaterialFilter.redactAuthentication(e.error) : null,
      responseSnippetRedacted: AuthMaterialFilter.redactAuthentication(e.responseSnippetRedacted),
    };
  });
  return `${JSON.stringify(rows, null, 2)}\n`;
}

function buildCatalogJson(report: ResearchReport): string {
  const rows = report.catalog.map((c) => ({
    id: c.id,
    title: AuthMaterialFilter.redactAuthentication(c.title),
    section: c.section,
    page: c.page ?? null,
    purpose: AuthMaterialFilter.redactAuthentication(c.purpose),
    api: c.api ?? null,
    params: c.params,
    status: c.status,
    note: AuthMaterialFilter.redactAuthentication(c.note),
  }));
  return `${JSON.stringify(rows, null, 2)}\n`;
}

function buildErrorsJson(report: ResearchReport): string {
  return `${JSON.stringify(report.errors.map((e) => AuthMaterialFilter.redactAuthentication(e)), null, 2)}\n`;
}

function buildSkippedJson(skipped: SkippedResource[]): string {
  const rows = skipped.map((s) => ({
    path: AuthMaterialFilter.redactAuthentication(s.path),
    reason: AuthMaterialFilter.redactAuthentication(s.reason),
    sizeBytes: s.sizeBytes ?? null,
  }));
  return `${JSON.stringify(rows, null, 2)}\n`;
}

function buildIncompleteReasons(
  input: ResearchExportInput,
  skipped: SkippedResource[],
  includedSources: Set<string>
): string[] {
  const reasons: string[] = [];
  const rawCount = Object.keys(input.rawResources).length;
  const missingSources = rawCount - includedSources.size;
  if (missingSources > 0) reasons.push(`${missingSources} source resources not stored in the archive`);
  if (skipped.length > 0) reasons.push(`${skipped.length} resources not stored (see skipped/skipped-resources.json)`);
  const truncatedCount = Object.values(input.rawResources).filter((r) => r.truncated).length;
  if (truncatedCount > 0) reasons.push(`${truncatedCount} resources stored truncated at the read limit`);
  if (input.report.probeLimitPaths.length > 0) {
    reasons.push(`${input.report.probeLimitPaths.length} paths not probed because the probe limit was reached`);
  }
  if (input.report.note.toLowerCase().includes('предел документов')) {
    reasons.push('document limit reached');
  }
  if (input.report.errors.length > 0) {
    reasons.push(`${input.report.errors.length} scan errors recorded`);
  }
  if (input.report.status === ResearchStatus.PAUSED_SESSION) {
    reasons.push('scan paused by an expired session');
  } else if (input.report.status === ResearchStatus.FAILED) {
    reasons.push(`scan failed: ${input.report.note}`);
  }
  return Array.from(new Set(reasons));
}

function formatStamp(millis: number): string {
  const d = new Date(millis);
  const pad = (n: number, len = 2) => String(n).padStart(len, '0');
  return `${d.getFullYear()}${pad(d.getMonth() + 1)}${pad(d.getDate())}-${pad(d.getHours())}${pad(d.getMinutes())}${pad(d.getSeconds())}-${pad(d.getMilliseconds(), 3)}`;
}

async function generatedRecord(path: string, bytes: Uint8Array): Promise<FileRecord> {
  const hash = await sha256Hex(bytes);
  return {
    path,
    storedBytes: bytes.byteLength,
    storedSha256: hash,
    originalBytes: bytes.byteLength,
    originalSha256: hash,
    truncated: false,
    source: 'generated',
    requestPath: null,
    httpStatus: null,
  };
}

async function makeMetadata(
  input: ResearchExportInput,
  entryRecords: FileRecord[],
  contentBytes: number,
  skipped: SkippedResource[],
  content: string[],
  pending: Map<string, StoredEntry>,
  reasonsOverride: string[]
): Promise<{ manifest: Uint8Array; checksums: Uint8Array; totalBytes: number }> {
  const records: ManifestFileMeta[] = entryRecords.map((r) => ({
    path: r.path,
    size: r.storedBytes,
    sha256: r.storedSha256,
  }));
  const includedSources = new Set(
    content.map((k) => pending.get(k)?.sourceKey).filter((s): s is string => Boolean(s))
  );
  const complete = reasonsOverride.length === 0;

  let total = contentBytes;
  let manifest: Uint8Array = new Uint8Array(0);
  let checksums: Uint8Array = new Uint8Array(0);

  for (let pass = 0; pass < 8; pass++) {
    const manifestObj = {
      resourcesFound: input.report.documents.length,
      resourcesProvided: Object.keys(input.rawResources).length,
      resourcesDownloaded: Object.keys(input.rawResources).length,
      sourceResourcesIncluded: includedSources.size,
      sourceResourcesMissing: Object.keys(input.rawResources).length - includedSources.size,
      resourcesStoredInArchive: records.filter(
        (r) => r.path.startsWith('research-package/webui/') || r.path.startsWith('research-package/api-responses/')
      ).length,
      resourcesSkipped: skipped.length,
      truncatedResources: Object.values(input.rawResources).filter((r) => r.truncated).length,
      scanStatus: input.report.status,
      archiveEntryCount: records.length + 2,
      archiveUncompressedBytes: total,
      endpointsChecked: input.report.endpoints.length,
      reportErrorCount: input.report.errors.length,
      complete,
      files: entryRecords.map((entry) => ({
        path: entry.path.replace(/^research-package\//, ''),
        size: entry.storedBytes,
        sha256: entry.storedSha256,
        originalSize: entry.originalBytes ?? entry.storedBytes,
        originalSha256: entry.originalSha256 ?? entry.storedSha256,
        truncated: entry.truncated,
        source: entry.source,
        ...(entry.requestPath ? { requestPath: entry.requestPath } : {}),
        ...(entry.httpStatus != null ? { httpStatus: entry.httpStatus } : {}),
      })),
      manifestListsItself: false,
      metadataNotSelfListed: ['manifest.json', 'checksums/sha256.txt'],
      skippedResources: Array.from(new Set(skipped.map((s) => `${s.path}: ${s.reason}`))),
      incompleteReasons: reasonsOverride,
    };
    const redactedText = AuthMaterialFilter.redactAuthentication(JSON.stringify(manifestObj));
    manifest = utf8Encoder.encode(redactedText);
    const manifestHash = await sha256Hex(manifest);
    const checksumRecords: ManifestFileMeta[] = [
      ...records,
      { path: MANIFEST_PATH, size: manifest.byteLength, sha256: manifestHash },
    ];
    checksums = utf8Encoder.encode(
      `${checksumRecords.map((c) => `${c.sha256}  ${c.path.replace(/^research-package\//, '')}`).join('\n')}\n`
    );
    const calculated = contentBytes + manifest.byteLength + checksums.byteLength;
    if (calculated === total) {
      return { manifest, checksums, totalBytes: calculated };
    }
    total = calculated;
  }
  return { manifest, checksums, totalBytes: total };
}

export const ResearchPackageExporter = {
  async export(input: ResearchExportInput): Promise<ResearchExportResult> {
    const errors: string[] = [];
    const skippedMap = new Map<string, SkippedResource>();

    const addSkip = (path: string, reason: string, sizeBytes?: number | null) => {
      const k = `${path}|${reason}`;
      if (!skippedMap.has(k)) {
        skippedMap.set(k, { path, reason, sizeBytes: sizeBytes ?? null });
      }
    };

    for (const res of input.skippedResources) {
      addSkip(res.path, res.reason, res.sizeBytes);
    }

    const pending = new Map<string, StoredEntry>();
    const addPending = (path: string, bytes: Uint8Array, record: FileRecord, sourceKey: string | null = null) => {
      const normalized = normalizeArchivePath(path);
      if (!normalized) {
        addSkip(path, 'unsafe archive path');
        return false;
      }
      if (pending.has(normalized)) {
        addSkip(normalized, 'duplicate archive path');
        return false;
      }
      pending.set(normalized, {
        bytes,
        record: { ...record, path: normalized },
        sourceKey,
      });
      return true;
    };

    for (const key of Object.keys(input.rawResources).sort()) {
      const resource = input.rawResources[key];
      const name = key.replace(/^\/+/, '');
      if (!normalizeArchivePath(key)) {
        addSkip(key, 'unsafe source path');
        continue;
      }
      const entryPath = key.startsWith('api-responses/')
        ? `research-package/api-responses/${sectionForPath(key.slice('api-responses/'.length))}/${key.slice('api-responses/'.length)}`
        : `research-package/webui/${webuiKindDir(key)}/${name}`;

      const text = decodeUtf8Strict(resource.bytes);
      if (text === null) {
        addSkip(key, 'resource is not valid UTF-8 text', resource.bytes.byteLength);
        continue;
      }
      const storedBytes = utf8Encoder.encode(AuthMaterialFilter.redactAuthentication(text));
      const [storedSha, origSha] = await Promise.all([
        sha256Hex(storedBytes),
        sha256Hex(resource.bytes),
      ]);

      addPending(
        entryPath,
        storedBytes,
        {
          path: entryPath,
          storedBytes: storedBytes.byteLength,
          storedSha256: storedSha,
          originalBytes: resource.originalBytes,
          originalSha256: origSha,
          truncated: resource.truncated,
          source: resource.source,
          requestPath: resource.requestPath,
          httpStatus: resource.httpStatus ?? null,
        },
        key
      );
    }

    const generatedDocs: Array<[string, string]> = [
      ['research-package/device-info/device.json', buildDeviceJson(input)],
      ['research-package/scan-reports/report.json', researchReportToJson(input.report)],
      ['research-package/scan-reports/report.txt', researchReportToText(input.report)],
      ['research-package/network-log/network-log.json', buildNetworkLogJson(input.networkLog)],
      ['research-package/function-catalog/catalog.json', buildCatalogJson(input.report)],
      ['research-package/errors/errors.json', buildErrorsJson(input.report)],
    ];

    for (const [docPath, rawText] of generatedDocs) {
      const bytes = utf8Encoder.encode(AuthMaterialFilter.redactAuthentication(rawText));
      addPending(docPath, bytes, await generatedRecord(docPath, bytes));
    }

    const content: string[] = [];
    let contentBytes = 0;
    for (const key of Array.from(pending.keys())) {
      const stored = pending.get(key)!;
      if (stored.bytes.byteLength > MAX_RESOURCE_BYTES) {
        pending.delete(key);
        addSkip(key, `exceeds per-resource limit (${MAX_RESOURCE_BYTES} bytes)`, stored.bytes.byteLength);
      } else {
        content.push(key);
        contentBytes += stored.bytes.byteLength;
      }
    }

    let skippedEntry: StoredEntry = {
      bytes: new Uint8Array(0),
      record: await generatedRecord(SKIPPED_PATH, new Uint8Array(0)),
      sourceKey: null,
    };
    let metadata: { manifest: Uint8Array; checksums: Uint8Array; totalBytes: number } = {
      manifest: new Uint8Array(0),
      checksums: new Uint8Array(0),
      totalBytes: 0,
    };
    let incompleteReasons: string[] = [];

    while (true) {
      const skippedList = Array.from(skippedMap.values());
      const skippedBytes = utf8Encoder.encode(buildSkippedJson(skippedList));
      const skippedRec = await generatedRecord(SKIPPED_PATH, skippedBytes);
      skippedEntry = { bytes: skippedBytes, record: skippedRec, sourceKey: null };
      const entryRecords = [...content.map((k) => pending.get(k)!.record), skippedRec];
      const includedSources = new Set(
        content.map((k) => pending.get(k)!.sourceKey).filter((s): s is string => Boolean(s))
      );
      incompleteReasons = buildIncompleteReasons(input, skippedList, includedSources);
      metadata = await makeMetadata(
        input,
        entryRecords,
        contentBytes + skippedBytes.byteLength,
        skippedList,
        content,
        pending,
        incompleteReasons
      );
      if (
        metadata.totalBytes <= MAX_PACKAGE_BYTES &&
        metadata.manifest.byteLength <= MAX_RESOURCE_BYTES &&
        metadata.checksums.byteLength <= MAX_RESOURCE_BYTES
      ) {
        break;
      }
      const removed = content.pop();
      if (!removed) {
        return {
          fileName: '',
          blob: null,
          fileCount: 0,
          totalBytes: 0,
          errors: [...errors, 'Manifest/checksum cannot fit within package limits'],
          skippedCount: skippedMap.size,
          verified: false,
          complete: false,
          incompleteReasons,
          succeeded: false,
        };
      }
      const removedEntry = pending.get(removed)!;
      contentBytes -= removedEntry.bytes.byteLength;
      addSkip(removed, `omitted to keep the package within ${MAX_PACKAGE_BYTES} bytes`, removedEntry.bytes.byteLength);
    }

    const toWrite: StoredEntry[] = [
      ...content.map((k) => pending.get(k)!),
      skippedEntry,
      {
        bytes: metadata.manifest,
        record: await generatedRecord(MANIFEST_PATH, metadata.manifest),
        sourceKey: null,
      },
      {
        bytes: metadata.checksums,
        record: await generatedRecord(CHECKSUM_PATH, metadata.checksums),
        sourceKey: null,
      },
    ];

    const stamp = formatStamp(input.report.finishedAtMillis ?? input.report.startedAtMillis);
    const fileName = `huawei-research-package-${stamp}.zip`;

    const zip = new JSZip();
    const writtenRecords: ManifestFileMeta[] = [];
    let totalBytes = 0;

    for (const entry of toWrite) {
      zip.file(entry.record.path, entry.bytes);
      writtenRecords.push({
        path: entry.record.path,
        size: entry.bytes.byteLength,
        sha256: await sha256Hex(entry.bytes),
      });
      totalBytes += entry.bytes.byteLength;
    }

    let zipBytes: Uint8Array;
    try {
      zipBytes = await zip.generateAsync({ type: 'uint8array', compression: 'DEFLATE' });
    } catch (err) {
      return {
        fileName: '',
        blob: null,
        fileCount: 0,
        totalBytes: 0,
        errors: [...errors, `ZIP creation failed: ${err instanceof Error ? err.message : String(err)}`],
        skippedCount: skippedMap.size,
        verified: false,
        complete: false,
        incompleteReasons,
        succeeded: false,
      };
    }

    // Reopen and verify every entry hash & byte count
    try {
      const reopened = await JSZip.loadAsync(zipBytes);
      const entryNames = Object.keys(reopened.files).filter((n) => !reopened.files[n].dir);
      if (entryNames.length !== writtenRecords.length) {
        return {
          fileName: '',
          blob: null,
          fileCount: 0,
          totalBytes: 0,
          errors: [...errors, `ZIP verification failed: ${entryNames.length} entries, expected ${writtenRecords.length}`],
          skippedCount: skippedMap.size,
          verified: false,
          complete: false,
          incompleteReasons,
          succeeded: false,
        };
      }
      for (const rec of writtenRecords) {
        const f = reopened.file(rec.path);
        if (!f) {
          return {
            fileName: '',
            blob: null,
            fileCount: 0,
            totalBytes: 0,
            errors: [...errors, `ZIP verification failed: missing ${rec.path}`],
            skippedCount: skippedMap.size,
            verified: false,
            complete: false,
            incompleteReasons,
            succeeded: false,
          };
        }
        const raw = await f.async('uint8array');
        if (raw.byteLength !== rec.size || (await sha256Hex(raw)) !== rec.sha256) {
          return {
            fileName: '',
            blob: null,
            fileCount: 0,
            totalBytes: 0,
            errors: [...errors, `ZIP verification failed: ${rec.path} checksum/size mismatch`],
            skippedCount: skippedMap.size,
            verified: false,
            complete: false,
            incompleteReasons,
            succeeded: false,
          };
        }
      }
    } catch (err) {
      return {
        fileName: '',
        blob: null,
        fileCount: 0,
        totalBytes: 0,
        errors: [...errors, `ZIP verification failed: ${err instanceof Error ? err.message : String(err)}`],
        skippedCount: skippedMap.size,
        verified: false,
        complete: false,
        incompleteReasons,
        succeeded: false,
      };
    }

    const blob = new Blob([zipBytes.slice().buffer], { type: 'application/zip' });
    const complete = incompleteReasons.length === 0 && errors.length === 0;
    return {
      fileName,
      blob,
      fileCount: writtenRecords.length,
      totalBytes,
      errors,
      skippedCount: skippedMap.size,
      verified: true,
      complete,
      incompleteReasons,
      succeeded: true,
    };
  },
};

export { redactJsonValue };
