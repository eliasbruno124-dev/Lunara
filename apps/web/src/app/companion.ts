import { ApiError } from '../http';
import type { CheckIn } from '../types';
import type { AppContext } from './context';

const TIP_VARIANTS = 101;

/** The part of Lunara two people use together: tips, questions and answers. */
export class Companion {
  constructor(private readonly context: AppContext) {}

  async askCheckIn(prompt: string | null): Promise<boolean> {
    const { announce, api } = this.context;
    try {
      this.replaceCheckIn(await api.askCheckIn(prompt));
      return true;
    } catch (error) {
      const refused = error instanceof ApiError && error.status === 409;
      announce(refused ? 'checkInNotPossible' : 'messageNotSent');
      return false;
    }
  }

  async answerCheckIn(id: string, response: string): Promise<boolean> {
    const { announce, api } = this.context;
    try {
      this.replaceCheckIn(await api.answerCheckIn(id, response));
      return true;
    } catch (error) {
      const expired = error instanceof ApiError && error.status === 404;
      if (expired) this.removeCheckIn(id);
      announce(expired ? 'checkInExpired' : 'messageNotSent');
      return false;
    }
  }

  async dismissCheckIn(id: string): Promise<void> {
    const { announce, api } = this.context;
    try {
      await api.dismissCheckIn(id);
      this.removeCheckIn(id);
    } catch {
      announce('messageNotSent');
    }
  }

  async markTipHelpful(): Promise<void> {
    const { announce, api, store } = this.context;
    const { tip } = store.state;
    if (!tip) return;
    store.update({ tipRated: true });
    try {
      await api.rateTip(tip.id, { helpful: true });
    } catch {
      store.update({ tipRated: false });
      announce('changeNotSaved');
    }
  }

  /** Never suggests this tip again and shows another one. */
  async rejectTip(): Promise<void> {
    const { announce, api, store } = this.context;
    const { tip, tipVariant } = store.state;
    if (!tip) return;
    try {
      await api.rateTip(tip.id, { helpful: false, dismissed: true });
      await this.showTip(tipVariant);
    } catch {
      announce('changeNotSaved');
    }
  }

  async nextTip(): Promise<void> {
    const { announce, store } = this.context;
    try {
      await this.showTip((store.state.tipVariant + 1) % TIP_VARIANTS);
    } catch {
      announce('tipNotLoaded');
    }
  }

  private async showTip(tipVariant: number): Promise<void> {
    const { api, storageOf, store } = this.context;
    const { user } = store.state;
    const tip = await api.todayTip(tipVariant);
    if (!user || store.state.user?.id !== user.id) return;
    await storageOf(user).keep({ 'partner-tip': tip });
    store.update({ tip, tipVariant, tipRated: false });
  }

  private replaceCheckIn(checkIn: CheckIn): void {
    const { store } = this.context;
    store.update({ checkIns: [checkIn, ...store.state.checkIns.filter(({ id }) => id !== checkIn.id)] });
  }

  private removeCheckIn(id: string): void {
    const { store } = this.context;
    store.update({ checkIns: store.state.checkIns.filter((checkIn) => checkIn.id !== id) });
  }
}
