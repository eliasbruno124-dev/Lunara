import type { PortableProfile } from '../backup';
import type { CycleProfile, Prediction, SpecialMode, UserIdentity } from '../types';
import { serverTracker, type AppContext } from './context';
import type { LocalVault } from './local-vault';
import { oneAtATime } from './one-at-a-time';
import type { ServerData } from './server-data';
import type { Remote } from './state';

const SPECIAL_MODES: readonly SpecialMode[] = [
  'NONE', 'HORMONAL_CONTRACEPTION', 'PREGNANCY', 'POSTPARTUM', 'MENOPAUSE_TRANSITION', 'PAUSED',
];

function fromVault(profile: PortableProfile): CycleProfile {
  return {
    typicalCycleLengthOptional: profile.typicalCycleLength,
    typicalPeriodLengthOptional: profile.typicalPeriodLength,
    fertilityPredictionEnabled: profile.fertilityPredictionEnabled,
    predictionPaused: profile.predictionPaused,
    specialMode: SPECIAL_MODES.find((mode) => mode === profile.specialMode) ?? 'NONE',
  };
}

function toVault(profile: PortableProfile, patch: Partial<CycleProfile>): PortableProfile {
  const next = { ...fromVault(profile), ...patch };
  return {
    ...profile,
    typicalCycleLength: next.typicalCycleLengthOptional,
    typicalPeriodLength: next.typicalPeriodLengthOptional,
    fertilityPredictionEnabled: next.fertilityPredictionEnabled,
    predictionPaused: next.predictionPaused,
    specialMode: next.specialMode,
  };
}

/** Life phase, known cycle length and optional estimates, the inputs of the forecast. */
export class CycleSettings {
  private readonly inOrder = oneAtATime();

  constructor(
    private readonly context: AppContext,
    private readonly vault: LocalVault,
    private readonly data: ServerData,
  ) {}

  async load(): Promise<void> {
    const { api, store } = this.context;
    if (store.state.localMode) {
      store.update({ profile: { status: 'ready', value: fromVault(store.state.vaultExtras.profile) } });
      return;
    }
    const user = serverTracker(store.state);
    const known = store.state.profile;
    if (!user || known.status === 'loading' || known.status === 'saving') return;
    if (!known.value) store.update({ profile: { status: 'loading', value: null } });
    const profile = await this.inOrder(() => api.cycleProfile().then<Remote<CycleProfile>, Remote<CycleProfile>>(
      (value) => ({ status: 'ready', value }),
      () => (known.value ? known : { status: 'failed', value: null }),
    ));
    if (store.state.user?.id === user.id && store.state.profile.status !== 'saving') store.update({ profile });
  }

  async save(patch: Partial<CycleProfile>): Promise<boolean> {
    const { announce, store } = this.context;
    const before = store.state.profile;
    if (before.status !== 'ready') return false;
    store.update({ profile: { status: 'saving', value: { ...before.value, ...patch } } });
    try {
      if (store.state.localMode) await this.saveInVault(patch);
      else await this.saveOnServer(patch);
      announce('changeSaved');
      return true;
    } catch {
      if (store.state.user) store.update({ profile: before });
      announce('changeNotSaved');
      return false;
    }
  }

  private async saveInVault(patch: Partial<CycleProfile>): Promise<void> {
    const { store } = this.context;
    await this.vault.save(({ periods, extras }) => ({ periods, extras: { ...extras, profile: toVault(extras.profile, patch) } }));
    store.update({ profile: { status: 'ready', value: fromVault(store.state.vaultExtras.profile) } });
  }

  private async saveOnServer(patch: Partial<CycleProfile>): Promise<void> {
    const { api, store } = this.context;
    const user = serverTracker(store.state);
    if (!user) throw new Error('Nobody is signed in');
    const saved = await this.inOrder(() => api.updateCycleProfile(patch));
    if (store.state.user?.id !== user.id) return;
    const { sharing } = store.state;
    store.update({
      profile: { status: 'ready', value: saved },
      // Turning the estimate off also revokes its sharing on the server.
      ...(!saved.fertilityPredictionEnabled && sharing.value
        ? { sharing: { ...sharing, value: { ...sharing.value, shareFertileWindow: false } } }
        : {}),
    });
    if (saved.predictionPaused || saved.specialMode !== 'NONE') {
      await this.replacePrediction(user, saved.predictionPaused ? 'PREDICTION_PAUSED' : 'SPECIAL_MODE');
    }
    await this.data.update();
  }

  /** An old estimate must not come back from the cache, even if loading the new state fails. */
  private async replacePrediction(user: UserIdentity, reason: string): Promise<void> {
    const prediction: Prediction = { available: false, confidence: 'NONE', reason };
    await this.context.storageOf(user).keep({ prediction });
    this.context.store.update({ prediction });
  }
}
