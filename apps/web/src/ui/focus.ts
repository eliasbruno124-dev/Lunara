import { useEffect, useRef } from 'preact/hooks';

/** What the page is about. A screen reader goes on from here, and the next Tab leads into the page. */
function focusHeadline(): void {
  const headline = document.querySelector<HTMLElement>('main :is(h1, h2)[tabindex="-1"]');
  (headline ?? document.querySelector<HTMLElement>('main'))?.focus({ preventScroll: true });
}

/** Every new place starts at its top. The first one is left alone, the browser has only just opened it. */
export function useArrival(place: string | null): void {
  const previous = useRef<string | null>(null);
  useEffect(() => {
    const arrived = previous.current !== null && place !== previous.current;
    previous.current = place;
    if (!arrived) return;
    window.scrollTo(0, 0);
    focusHeadline();
  }, [place]);
}

/**
 * A button often goes together with what it was for: the entry is deleted, the question answered. The
 * keyboard would then start over at the top of the document, so the closest part that is left takes over.
 */
export function useKeptFocus(): void {
  useEffect(() => {
    let path: HTMLElement[] = [];
    const remember = (event: FocusEvent) => {
      path = event.composedPath().filter((part) => part instanceof HTMLElement);
    };
    // Some browsers also say goodbye to an element they remove, but a moment before it is gone.
    const forget = () => queueMicrotask(() => {
      if (path[0]?.isConnected && document.activeElement !== path[0]) path = [];
    });
    const observer = new MutationObserver(() => {
      if (!path.length || path[0]!.isConnected || document.activeElement !== document.body) return;
      const rest = path.find((part) => part.isConnected && part.tabIndex === -1 && part.hasAttribute('tabindex'));
      path = [];
      if (rest && rest.tagName !== 'MAIN') rest.focus({ preventScroll: true });
      else focusHeadline();
    });
    observer.observe(document.body, { childList: true, subtree: true });
    document.addEventListener('focusin', remember);
    document.addEventListener('focusout', forget);
    return () => {
      observer.disconnect();
      document.removeEventListener('focusin', remember);
      document.removeEventListener('focusout', forget);
    };
  }, []);
}
