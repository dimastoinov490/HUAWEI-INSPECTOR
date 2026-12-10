import type { ConnectedClientInfo } from '../models/diagnosticModels';

export enum ClientState {
  ACTIVE = 'ACTIVE',
  INACTIVE = 'INACTIVE',
  UNKNOWN = 'UNKNOWN',
}

export const CLIENT_STATE_LABELS: Record<ClientState, string> = {
  [ClientState.ACTIVE]: 'Подключено',
  [ClientState.INACTIVE]: 'Отключено',
  [ClientState.UNKNOWN]: 'Состояние неизвестно',
};

export enum ClientStateSource {
  ROUTER_FIELD = 'ROUTER_FIELD',
  ROUTER_PRESENCE = 'ROUTER_PRESENCE',
  UNKNOWN = 'UNKNOWN',
}

export const CLIENT_STATE_SOURCE_LABELS: Record<ClientStateSource, string> = {
  [ClientStateSource.ROUTER_FIELD]: 'Поле статуса роутера',
  [ClientStateSource.ROUTER_PRESENCE]: 'Отсутствует в полном ответе роутера',
  [ClientStateSource.UNKNOWN]: 'Доказательств нет',
};

export interface ClientEntry {
  mac: string;
  name?: string | null;
  ipAddress?: string | null;
  connectionType?: string | null;
  statusText?: string | null;
  state: ClientState;
  stateSource: ClientStateSource;
  firstSeenMillis: number;
  lastSeenMillis: number;
}

export function clientEntryLabel(entry: ClientEntry): string {
  return entry.name || 'Устройство без имени';
}

export function clientEntryStateLabel(entry: ClientEntry): string {
  if (entry.stateSource === ClientStateSource.UNKNOWN) return CLIENT_STATE_LABELS[entry.state];
  return `${CLIENT_STATE_LABELS[entry.state]} (${CLIENT_STATE_SOURCE_LABELS[entry.stateSource]})`;
}

export enum ClientEventType {
  APPEARED = 'APPEARED',
  DISAPPEARED = 'DISAPPEARED',
  RETURNED = 'RETURNED',
}

export const CLIENT_EVENT_LABELS: Record<ClientEventType, string> = {
  [ClientEventType.APPEARED]: 'Устройство появилось',
  [ClientEventType.DISAPPEARED]: 'Устройство пропало',
  [ClientEventType.RETURNED]: 'Устройство вернулось',
};

export interface ClientEvent {
  timestampMillis: number;
  type: ClientEventType;
  mac: string;
  label: string;
}

export interface ClientUpdate {
  activeClients: ClientEntry[];
  knownClients: ClientEntry[];
  events: ClientEvent[];
  invalidRows: number;
  sourceNote: string;
  unknownClients: ClientEntry[];
  answerUsable: boolean;
  absentFromAnswer: number;
  stateNote: string;
  lastUpdateMillis?: number | null;
}

export interface ClientRow {
  macAddress?: string | null;
  name?: string | null;
  ipAddress?: string | null;
  connectionType?: string | null;
  statusText?: string | null;
  active?: boolean | null;
}

export const MacAddress = {
  normalize(raw?: string | null): string | null {
    const text = raw?.trim();
    if (!text) return null;
    if (!/^[0-9A-Za-z:\-.]+$/.test(text)) return null;
    const hex = text.replace(/[^0-9A-Fa-f]/g, '').toLowerCase();
    if (hex.length !== 12 || /^0+$/.test(hex)) return null;
    return hex.match(/.{2}/g)!.join(':');
  },
};

const ACTIVE_TEXTS = [
  'connected', 'active', 'online', 'associated', 'up',
  'подключено', 'активно', 'в сети', 'подключён', 'подключен',
  '已连接', '连接',
];

const INACTIVE_TEXTS = [
  'disconnected', 'inactive', 'offline', 'down', 'idle', 'not connected',
  'неактивно', 'отключено', 'отключён', 'отключен', 'не подключено', 'не в сети',
  '未连接', '断开',
];

export const ClientStatusResolver = {
  fromFlag(raw?: string | null): boolean | null {
    const text = raw?.trim().toLowerCase();
    if (!text) return null;
    if (text === '1' || text === 'true' || text === 'yes' || text === 'on') return true;
    if (text === '0' || text === 'false' || text === 'no' || text === 'off') return false;
    return null;
  },

  fromText(raw?: string | null): ClientState | null {
    const text = raw?.trim().toLowerCase();
    if (!text) return null;
    const flag = this.fromFlag(text);
    if (flag !== null) return flag ? ClientState.ACTIVE : ClientState.INACTIVE;
    if (ACTIVE_TEXTS.includes(text)) return ClientState.ACTIVE;
    if (INACTIVE_TEXTS.includes(text)) return ClientState.INACTIVE;
    if (ACTIVE_TEXTS.some((t) => text.startsWith(t))) return ClientState.ACTIVE;
    if (INACTIVE_TEXTS.some((t) => text.startsWith(t))) return ClientState.INACTIVE;
    return null;
  },

  resolve(activeFlag?: boolean | null, statusText?: string | null): ClientState {
    if (activeFlag != null) return activeFlag ? ClientState.ACTIVE : ClientState.INACTIVE;
    return this.fromText(statusText) ?? ClientState.UNKNOWN;
  },
};

export const ClientRowMapper = {
  from(clients: ConnectedClientInfo[]): ClientRow[] {
    return clients.map((c) => {
      const flag = ClientStatusResolver.fromFlag(c.status);
      const textState = ClientStatusResolver.fromText(c.status);
      const active =
        flag !== null
          ? flag
          : textState === ClientState.ACTIVE
            ? true
            : textState === ClientState.INACTIVE
              ? false
              : null;
      return {
        macAddress: c.macAddress,
        name: c.hostName,
        ipAddress: c.ipAddress,
        connectionType: c.connectionType,
        statusText: c.status,
        active,
      };
    });
  },
};

export class ClientMonitor {
  static readonly MAX_EVENTS = 200;
  static readonly DEFAULT_SOURCE = 'Ответ роутера: /api/wlan/host-list, station-information, lan/HostInfo';

  private readonly known = new Map<string, ClientEntry>();
  private eventList: ClientEvent[] = [];
  private lastUpdateMillis: number | null = null;
  private lastInvalidRows = 0;
  private lastAbsent = 0;

  lastUpdate(): number | null {
    return this.lastUpdateMillis;
  }

  events(): ClientEvent[] {
    return [...this.eventList];
  }

  knownClients(): ClientEntry[] {
    return Array.from(this.known.values()).sort((a, b) => b.lastSeenMillis - a.lastSeenMillis);
  }

  restoreEvents(saved: ClientEvent[]): void {
    this.eventList = [...saved]
      .sort((a, b) => a.timestampMillis - b.timestampMillis)
      .slice(-ClientMonitor.MAX_EVENTS);
  }

  update(timestampMillis: number, rows: ClientRow[], sourceNote = ClientMonitor.DEFAULT_SOURCE): ClientUpdate {
    if (rows.length === 0) return this.noteEmptyAnswer(timestampMillis, sourceNote);

    let invalid = 0;
    const seenMacs = new Set<string>();
    const newEvents: ClientEvent[] = [];

    for (const row of rows) {
      const mac = MacAddress.normalize(row.macAddress);
      if (!mac) {
        invalid++;
        continue;
      }
      if (seenMacs.has(mac)) continue;
      seenMacs.add(mac);

      const previous = this.known.get(mac) ?? null;
      const state = ClientStatusResolver.resolve(row.active, row.statusText);
      const entry: ClientEntry = {
        mac,
        name: row.name?.trim() || null,
        ipAddress: row.ipAddress?.trim() || null,
        connectionType: row.connectionType?.trim() || null,
        statusText: row.statusText?.trim() || null,
        state,
        stateSource:
          state === ClientState.UNKNOWN ? ClientStateSource.UNKNOWN : ClientStateSource.ROUTER_FIELD,
        firstSeenMillis: previous?.firstSeenMillis ?? timestampMillis,
        lastSeenMillis: timestampMillis,
      };
      this.known.set(mac, entry);
      newEvents.push(...this.transitionEvents(previous, entry, timestampMillis));
    }

    let absent = 0;
    for (const [mac, entry] of Array.from(this.known.entries())) {
      if (seenMacs.has(mac) || entry.state === ClientState.INACTIVE) continue;
      absent++;
      const updated: ClientEntry = {
        ...entry,
        state: ClientState.INACTIVE,
        stateSource: ClientStateSource.ROUTER_PRESENCE,
        lastSeenMillis: timestampMillis,
      };
      this.known.set(mac, updated);
      if (entry.state === ClientState.ACTIVE) {
        newEvents.push({
          timestampMillis,
          type: ClientEventType.DISAPPEARED,
          mac,
          label: clientEntryLabel(updated),
        });
      }
    }

    return this.finish(timestampMillis, newEvents, invalid, absent, sourceNote, true);
  }

  noteEmptyAnswer(
    timestampMillis: number,
    sourceNote = 'Роутер не вернул список клиентов'
  ): ClientUpdate {
    return this.finish(timestampMillis, [], 0, 0, sourceNote, false);
  }

  private transitionEvents(
    previous: ClientEntry | null,
    entry: ClientEntry,
    timestampMillis: number
  ): ClientEvent[] {
    const out: ClientEvent[] = [];
    const label = clientEntryLabel(entry);
    if (!previous) {
      if (entry.state === ClientState.ACTIVE) {
        out.push({ timestampMillis, type: ClientEventType.APPEARED, mac: entry.mac, label });
      }
      return out;
    }
    if (previous.state === ClientState.ACTIVE && entry.state === ClientState.INACTIVE) {
      out.push({ timestampMillis, type: ClientEventType.DISAPPEARED, mac: entry.mac, label });
    } else if (previous.state === ClientState.UNKNOWN && entry.state === ClientState.ACTIVE) {
      out.push({ timestampMillis, type: ClientEventType.APPEARED, mac: entry.mac, label });
    } else if (previous.state === ClientState.INACTIVE && entry.state === ClientState.ACTIVE) {
      out.push({ timestampMillis, type: ClientEventType.RETURNED, mac: entry.mac, label });
    }
    return out;
  }

  private finish(
    timestampMillis: number,
    newEvents: ClientEvent[],
    invalid: number,
    absent: number,
    sourceNote: string,
    answerUsable: boolean
  ): ClientUpdate {
    this.eventList.push(...newEvents);
    if (this.eventList.length > ClientMonitor.MAX_EVENTS) {
      this.eventList = this.eventList.slice(-ClientMonitor.MAX_EVENTS);
    }
    if (this.lastUpdateMillis == null || timestampMillis > this.lastUpdateMillis) {
      this.lastUpdateMillis = timestampMillis;
    }
    if (answerUsable) {
      this.lastInvalidRows = invalid;
      this.lastAbsent = absent;
    }

    const all = this.knownClients();
    const activeClients = all
      .filter((c) => c.state === ClientState.ACTIVE)
      .sort((a, b) => clientEntryLabel(a).toLowerCase().localeCompare(clientEntryLabel(b).toLowerCase()));
    const unknownClients = all.filter((c) => c.state === ClientState.UNKNOWN);
    const inactiveCount = all.filter((c) => c.state === ClientState.INACTIVE).length;

    return {
      activeClients,
      knownClients: all,
      events: newEvents,
      invalidRows: invalid,
      sourceNote,
      unknownClients,
      answerUsable,
      absentFromAnswer: absent,
      lastUpdateMillis: this.lastUpdateMillis,
      stateNote: answerUsable
        ? `Активных: ${activeClients.length}, отключено: ${inactiveCount}, неизвестно: ${unknownClients.length}.`
        : 'Список клиентов не пришёл. Состояния не изменены, события не созданы.',
    };
  }

  clear(): void {
    this.known.clear();
    this.eventList = [];
    this.lastUpdateMillis = null;
    this.lastInvalidRows = 0;
    this.lastAbsent = 0;
  }
}

export interface ClientEventStore {
  load(): ClientEvent[];
  save(events: ClientEvent[]): void;
  clear(): void;
}

const CLIENT_EVENTS_KEY = 'hri_client_events_v1';

export class LocalStorageClientEventStore implements ClientEventStore {
  private readonly key: string;
  constructor(key = CLIENT_EVENTS_KEY) {
    this.key = key;
  }

  load(): ClientEvent[] {
    try {
      const raw = localStorage.getItem(this.key);
      if (!raw) return [];
      return ClientEventCodec.decode(raw);
    } catch {
      return [];
    }
  }

  save(events: ClientEvent[]): void {
    try {
      localStorage.setItem(this.key, ClientEventCodec.encode(events));
    } catch {
      // ignore
    }
  }

  clear(): void {
    try {
      localStorage.removeItem(this.key);
    } catch {
      // ignore
    }
  }
}

export const ClientEventCodec = {
  encode(events: ClientEvent[]): string {
    return events
      .map((e) =>
        [
          String(e.timestampMillis),
          e.type,
          e.mac,
          e.label.replace(/\|/g, '/').replace(/\n/g, ' '),
        ].join('|')
      )
      .join('\n');
  },

  decode(text: string): ClientEvent[] {
    const out: ClientEvent[] = [];
    for (const line of text.split(/\r?\n/)) {
      if (!line.trim()) continue;
      const parts = line.split('|');
      if (parts.length < 4) continue;
      const ts = Number(parts[0].trim());
      if (!Number.isFinite(ts)) continue;
      const type = parts[1] as ClientEventType;
      if (!Object.values(ClientEventType).includes(type)) continue;
      const mac = MacAddress.normalize(parts[2]);
      if (!mac) continue;
      out.push({
        timestampMillis: ts,
        type,
        mac,
        label: parts.slice(3).join('|'),
      });
    }
    return out;
  },
};
