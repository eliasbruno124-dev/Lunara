/** Something that the other tabs of this browser have to know. */
export type TabNews =
  /** Who is signed in now, see `accountKey`. Null if nobody is. */
  | { kind: 'account'; account: string | null }
  /** The vault was changed, created or deleted. */
  | { kind: 'vault' };

/** Connects the tabs of one browser. They share a session and a storage, but each has a screen of its own. */
export class Tabs {
  private readonly channel = new BroadcastChannel('lunara');

  constructor(onNews: (news: TabNews) => void) {
    this.channel.onmessage = ({ data }: MessageEvent<TabNews>) => onNews(data);
  }

  tell(news: TabNews): void {
    this.channel.postMessage(news);
  }
}
