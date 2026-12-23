import { accountKey } from '../account-storage';
import { periodProblem, type PeriodProblem } from '../cycle/period-rules';
import type { MessageKey } from '../i18n';
import type { Outbox } from '../outbox';
import type { PeriodDates } from '../period-end';
import {
  parsePeriodFile,
  PERIOD_FILE_LIMIT,
  periodImportPlan,
  PeriodTransferError,
  type PeriodRange,
} from '../period-transfer';
import type { PeriodEvent, UserIdentity } from '../types';
import { serverTracker, type AppContext } from './context';
import type { LocalVault } from './local-vault';
import type { ServerData } from './server-data';

export interface ImportPreview {
  records: PeriodRange[];
  created: number;
  duplicates: number;
  conflicts: number;
}

/** Imports go straight to the server, so nothing may still be waiting in the queue. */
export class UnsyncedChangesError extends Error {
  constructor() {
    super('Queued changes have to be synchronized first');
    this.name = 'UnsyncedChangesError';
  }
}

/** One entry, written into the vault or into the queue for the server. */
interface PeriodWrite {
  vault: (periods: PeriodEvent[]) => PeriodEvent[];
  outbox: (outbox: Outbox) => void;
  done: MessageKey;
  undo: () => Promise<boolean>;
}

/** Adds, corrects and removes periods, in the vault or through the sync queue. */
export class PeriodBook {
  constructor(
    private readonly context: AppContext,
    private readonly vault: LocalVault,
    private readonly data: ServerData,
  ) {}

  problem(candidate: { id?: string; startDate: string; endDate: string | null }): PeriodProblem | null {
    const { periods, today } = this.context.store.state;
    return periodProblem(candidate, periods, today);
  }

  async add(startDate: string, endDate: string | null = null): Promise<boolean> {
    if (!this.writable || this.problem({ startDate, endDate })) return false;
    const id = crypto.randomUUID();
    const now = new Date().toISOString();
    return this.write({
      vault: (periods) => [
        { id, startDate, endDate, source: 'MANUAL', createdAt: now, updatedAt: now, version: 1 }, ...periods,
      ],
      outbox: (outbox) => outbox.add({ id, startDate, endDate }),
      done: 'periodSaved',
      undo: () => this.remove(id),
    });
  }

  async change(id: string, dates: Partial<PeriodDates>): Promise<boolean> {
    const period = this.find(id);
    if (!period || !this.writable || this.problem({ ...period, ...dates })) return false;
    const { startDate, endDate } = period;
    // Only what is different. The rest may have been changed in another tab in the meantime.
    const change: Partial<PeriodDates> = {
      ...(dates.startDate === undefined || dates.startDate === startDate ? {} : { startDate: dates.startDate }),
      ...(dates.endDate === undefined || dates.endDate === endDate ? {} : { endDate: dates.endDate }),
    };
    if (!Object.keys(change).length) return true;
    return this.write({
      vault: (periods) => periods.map((item) => (item.id === id
        ? { ...item, ...change, updatedAt: new Date().toISOString(), version: (item.version ?? 0) + 1 }
        : item)),
      outbox: (outbox) => outbox.change(id, change),
      done: 'periodSaved',
      undo: () => this.change(id, { startDate, endDate }),
    });
  }

  async remove(id: string): Promise<boolean> {
    const period = this.find(id);
    if (!period || !this.writable) return false;
    return this.write({
      vault: (periods) => periods.filter((item) => item.id !== id),
      outbox: (outbox) => outbox.remove(id),
      done: 'periodDeleted',
      undo: () => this.add(period.startDate, period.endDate),
    });
  }

  /** Reads a file and says what would happen. Nothing is stored yet. */
  async previewImport(file: File): Promise<ImportPreview> {
    if (file.size > PERIOD_FILE_LIMIT) throw new PeriodTransferError('size');
    const records = parsePeriodFile(await decodedText(file));
    const user = serverTracker(this.context.store.state);
    if (user) {
      const { create, duplicates, conflicts } = await this.importOnServer(user, records, { preview: true });
      return { records, created: create, duplicates, conflicts };
    }
    const { added, duplicates, conflicts } = periodImportPlan(this.context.store.state.periods, records);
    return { records, created: added.length, duplicates, conflicts };
  }

  async confirmImport(records: PeriodRange[]): Promise<void> {
    const user = serverTracker(this.context.store.state);
    if (user) {
      await this.importOnServer(user, records, { preview: false });
      await this.data.update();
      return;
    }
    await this.vault.save(({ periods, extras }) => {
      const { added, conflicts } = periodImportPlan(periods, records);
      if (conflicts) throw new PeriodTransferError('format');
      return { periods: [...periods, ...added.map((range) => ({ ...range, id: crypto.randomUUID(), source: 'IMPORT' }))], extras };
    });
  }

  private get writable(): boolean {
    return this.context.store.state.user?.role === 'TRACKER' && !this.vault.busy;
  }

  private find(id: string): PeriodEvent | undefined {
    return this.context.store.state.periods.find((period) => period.id === id);
  }

  private async write({ vault, outbox, done, undo }: PeriodWrite): Promise<boolean> {
    const { announce, identities, storageOf, store } = this.context;
    const user = serverTracker(store.state);
    try {
      if (user) {
        await identities.run(accountKey(user), () => storageOf(user).edit(outbox));
        await this.data.showStored();
      } else {
        await this.vault.save(({ periods, extras }) => ({ periods: vault(periods), extras }));
      }
    } catch {
      // Another tab may have changed or deleted the entry, so the screen shows what is there now.
      if (user) await this.data.showStored().catch(() => undefined);
      // An open dialog says it itself. A message would be hidden behind it.
      if (!store.state.dialog) announce('periodNotSaved');
      return false;
    }
    announce(done, {
      undo: async () => {
        if (!(await undo())) announce('periodNotSaved');
      },
    });
    // The answer arrives later. Offline the change simply waits.
    if (user) void this.data.update();
    return true;
  }

  private async importOnServer(user: UserIdentity, records: PeriodRange[], { preview }: { preview: boolean }) {
    const { api, identities, storageOf } = this.context;
    return identities.run(accountKey(user), async () => {
      const { outbox } = await storageOf(user).read();
      if (!navigator.onLine || outbox.changes.length) throw new UnsyncedChangesError();
      return (await api.importPeriods(records, preview)).periods;
    });
  }
}

/** Spreadsheets on Windows like to save UTF-16. A broken file is refused, never guessed. */
async function decodedText(file: File): Promise<string> {
  const bytes = new Uint8Array(await file.arrayBuffer());
  const encoding = bytes[0] === 0xff && bytes[1] === 0xfe
    ? 'utf-16le'
    : bytes[0] === 0xfe && bytes[1] === 0xff ? 'utf-16be' : 'utf-8';
  return new TextDecoder(encoding, { fatal: true }).decode(bytes);
}
