import type { PartnerTip } from './types';

/** Health institutions, consumer advice and journals the built-in tips refer to. */
const TRUSTED_HOSTS = new Set([
  'blogs.extension.iastate.edu',
  'cbtrust.org.uk',
  'dash.harvard.edu',
  'doi.org',
  'pmc.ncbi.nlm.nih.gov',
  'pubmed.ncbi.nlm.nih.gov',
  'womenshealth.gov',
  'www.aponet.de',
  'www.ccw.org.uk',
  'www.familienplanung.de',
  'www.gesundheit.gv.at',
  'www.gesundheitsinformation.de',
  'www.informedhealth.org',
  'www.nhs.uk',
  'www.verbraucherzentrale.de',
  'www.vzhh.de',
]);

/**
 * The address behind a tip's source, or null if the app should not open it.
 * Whatever a server sends, it cannot turn a tip into a link to somewhere else.
 */
export function tipSourceLink(source: PartnerTip['source']): string | null {
  if (!source || !URL.canParse(source.url)) return null;
  const url = new URL(source.url);
  const plain = url.protocol === 'https:' && !url.username && !url.password && !url.port && !url.hash;
  return plain && TRUSTED_HOSTS.has(url.hostname) ? url.href : null;
}
