import { createHash } from 'node:crypto';
import type { Express } from 'express';

type Language = 'en' | 'de';

const texts: Record<Language, Record<'title' | 'opening' | 'failed' | 'noScript' | 'open', string>> = {
  en: {
    title: 'Invitation to Lunara',
    opening: 'The invitation is being opened.',
    failed: 'The link is incomplete, or this browser does not let websites store anything. Open Lunara and enter the invitation code by hand.',
    noScript: 'Lunara needs JavaScript. Turn it on and open the link again.',
    open: 'Open Lunara',
  },
  de: {
    title: 'Einladung zu Lunara',
    opening: 'Die Einladung wird geöffnet.',
    failed: 'Der Link ist unvollständig, oder dieser Browser lässt Websites nichts speichern. Öffne Lunara und gib den Einladungscode von Hand ein.',
    noScript: 'Lunara braucht JavaScript. Schalte es ein und öffne den Link noch einmal.',
    open: 'Lunara öffnen',
  },
};

// This public page has no API access. It captures the fragment locally before
// the protected application redirects to the identity provider.
export const invitationCaptureScript = `(() => {
  const show = (message) => {
    for (const id of ['opening', 'failed']) document.getElementById(id).hidden = id !== message;
  };
  show('opening');
  try {
    const params = new URLSearchParams(location.hash.slice(1));
    const values = [...params.entries()];
    const code = (params.get('invite') || '').trim().toUpperCase();
    if (values.length !== 1 || values[0][0] !== 'invite' || !/^[A-HJ-NP-Z2-9]{8,12}$/.test(code)) {
      history.replaceState(null, '', '/invite');
      show('failed');
      return;
    }
    sessionStorage.setItem('lunara-invitation.v1', JSON.stringify({ invitationCode: code, capturedAt: Date.now() }));
    history.replaceState(null, '', '/invite');
    location.replace('/');
  } catch {
    show('failed');
  }
})();`;

// The colours of apps/web/src/styles/tokens.css. The page may not load any file,
// so it uses the system font.
export const invitationStyles = `
:root { color-scheme: light dark; --paper: #ffffff; --ink: #12242a; --ink-soft: #4a5c63; --on-ink: #ffffff; --period: #b3203c; }
@media (prefers-color-scheme: dark) {
  :root { --paper: #10191c; --ink: #e8eeee; --ink-soft: #aebdc1; --on-ink: #10191c; --period: #e5536f; }
}
body { margin: 0; background: var(--paper); color: var(--ink); font: 1rem/1.5 system-ui, sans-serif; }
main { box-sizing: border-box; max-width: 28.5rem; margin: 0 auto; padding: 1.5rem 1.25rem; }
.brand { display: flex; align-items: center; gap: 0.625rem; margin: 0 0 4rem; font-weight: 600; }
h1 { margin: 0; font-size: 2rem; line-height: 1.15; letter-spacing: -0.02em; }
p { margin: 0.75rem 0 0; color: var(--ink-soft); }
a {
  display: inline-flex; align-items: center; min-height: 3rem; margin-top: 2rem; padding: 0 1.25rem;
  border-radius: 0.625rem; background: var(--ink); color: var(--on-ink); font-weight: 600; text-decoration: none;
}
a:focus-visible { outline: 2px solid var(--ink); outline-offset: 3px; }`;

const brandMark = `<svg width="28" height="28" viewBox="80 80 340 340" fill="none" aria-hidden="true"><path d="M354 367 A146 146 0 1 1 354 145 M285 352 A100 100 0 0 1 220 161" stroke="currentColor" stroke-width="22" stroke-linecap="round"/><circle cx="389" cy="205" r="24" fill="var(--period)"/></svg>`;

function page(language: Language): string {
  const text = texts[language];
  return `<!doctype html>
<html lang="${language}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${text.title}</title>
<style>${invitationStyles}</style>
</head>
<body>
<main>
<div class="brand">${brandMark}Lunara</div>
<h1>${text.title}</h1>
<p id="opening" hidden>${text.opening}</p>
<p id="failed" role="alert" hidden>${text.failed}</p>
<noscript><p>${text.noScript}</p></noscript>
<a href="/" rel="noreferrer">${text.open}</a>
</main>
<script>${invitationCaptureScript}</script>
</body>
</html>`;
}

const hashOf = (source: string) => createHash('sha256').update(source).digest('base64');

export function installInvitationLanding(server: Express): void {
  const pages: Record<Language, string> = { en: page('en'), de: page('de') };
  const policy = [
    `default-src 'none'`,
    `script-src 'sha256-${hashOf(invitationCaptureScript)}'`,
    `style-src 'sha256-${hashOf(invitationStyles)}'`,
    `base-uri 'none'`,
    `form-action 'none'`,
    `frame-ancestors 'none'`,
  ].join('; ');
  server.get('/invite', (request, response) => {
    response.set({
      'Cache-Control': 'no-store, max-age=0',
      Pragma: 'no-cache',
      'Referrer-Policy': 'no-referrer',
      'X-Content-Type-Options': 'nosniff',
      'Content-Security-Policy': policy,
    });
    const language = request.acceptsLanguages('en', 'de') === 'de' ? 'de' : 'en';
    response.type('html').send(pages[language]);
  });
}
