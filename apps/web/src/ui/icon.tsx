const paths = {
  today: 'M20.5 12a8.5 8.5 0 1 1-17 0 8.5 8.5 0 0 1 17 0ZM12 7.5V12l3 2',
  calendar: 'M4 8a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2ZM4 10.5h16M8.5 3.5V6M15.5 3.5V6',
  history: 'M4 6.5h11M4 12h16M4 17.5h8',
  settings: 'M4 8h7M17 8h3M4 16h3M13 16h7M17 8a3 3 0 1 1-6 0 3 3 0 0 1 6 0ZM13 16a3 3 0 1 1-6 0 3 3 0 0 1 6 0Z',
  back: 'M14.5 5.5 8 12l6.5 6.5',
  forward: 'M9.5 5.5 16 12l-6.5 6.5',
  down: 'M5.5 9.5 12 16l6.5-6.5',
  close: 'm6 6 12 12M18 6 6 18',
  check: 'm5 12.5 4.5 4.5L19 7.5',
  sync: 'M19.5 12a7.5 7.5 0 0 1-13.4 4.6M4.5 12a7.5 7.5 0 0 1 13.4-4.6M18 3.5v4h-4M6 20.5v-4h4',
  offline: 'm4 4 16 16M8.5 11.3a6.9 6.9 0 0 1 2.4-1M5 8a11.8 11.8 0 0 1 3-2M12.8 6.1A11.6 11.6 0 0 1 19 8M9.8 15a3.5 3.5 0 0 1 4.3-.1M12 18.5h.01',
  waiting: 'M12 4v11M7.5 8.5 12 4l4.5 4.5M5 19.5h14',
  warning: 'M12 4.5 3.5 19h17ZM12 10v4M12 16.5h.01',
  external: 'M9 6H6a1 1 0 0 0-1 1v11a1 1 0 0 0 1 1h11a1 1 0 0 0 1-1v-3M13 5h6v6M19 5l-8 8',
  lock: 'M6 11h12v9H6ZM8.5 11V8a3.5 3.5 0 0 1 7 0v3',
} as const;

export type IconName = keyof typeof paths;

/** Decoration only. The control around it always carries the words. */
export function Icon({ name, size = 24 }: { name: IconName; size?: number }) {
  return (
    <svg
      width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75"
      stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false"
    >
      <path d={paths[name]} />
    </svg>
  );
}

/** The mark from public/icons/lunara.svg, drawn heavier so it holds up at small sizes. */
export function BrandMark({ size = 28 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="80 80 340 340" fill="none" aria-hidden="true" focusable="false">
      <path
        d="M354 367 A146 146 0 1 1 354 145 M285 352 A100 100 0 0 1 220 161"
        stroke="currentColor" stroke-width="22" stroke-linecap="round"
      />
      <circle cx="389" cy="205" r="24" fill="var(--period)" />
    </svg>
  );
}
