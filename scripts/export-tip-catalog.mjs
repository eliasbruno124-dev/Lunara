import { readFile, writeFile } from 'node:fs/promises';
import { createRequire } from 'node:module';

// Run after the API build. This is a documentation snapshot, never a database import.
const require = createRequire(import.meta.url);
const { TIP_CATALOG, tipSource } = require('../services/api/dist/tips/tip-catalog.js');
const output = new URL('../docs/partner-tips.seed.json', import.meta.url);

function translation(tip, language) {
  const builtIn = { ...tip, householdId: null, createdByUserId: null };
  const suffix = language === 'DE' ? 'De' : 'En';
  return {
    title: tip[`title${suffix}`],
    body: tip[`body${suffix}`],
    callToAction: tip[`callToAction${suffix}`],
    source: tipSource(builtIn, language),
  };
}

const snapshot = {
  schemaVersion: 2,
  locales: ['de', 'en'],
  tips: TIP_CATALOG.map((tip) => ({
    key: tip.id,
    category: tip.category,
    requiredSharedFields: tip.requiredSharedFields,
    applicablePhase: tip.applicablePhase,
    applicableSymptoms: tip.applicableSymptoms,
    translations: { de: translation(tip, 'DE'), en: translation(tip, 'EN') },
  })),
};
const content = `${JSON.stringify(snapshot, null, 2)}\n`;
if (process.argv.includes('--check')) {
  if (await readFile(output, 'utf8') !== content) throw new Error('Tip documentation is out of date');
} else {
  await writeFile(output, content);
}
console.log(`Tip documentation matches ${snapshot.tips.length} runtime entries`);
