#!/usr/bin/env node
/**
 * Checks that no key or password ends up in the public repository. It names the place and never
 * prints the value.
 *
 *   node scripts/secret-scan.mjs [--self-test]
 *
 * It reads every file that Git would commit. The workflow container-security.yml additionally
 * scans the whole history with gitleaks.
 */
import { execFileSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { readFileSync } from 'node:fs';
import process from 'node:process';
import { fileURLToPath, URL } from 'node:url';

const repository = fileURLToPath(new URL('..', import.meta.url));

/** Files that do not belong here, whatever they contain. */
const SECRET_FILE = /(?:^|\/)(?:\.env(?:\.(?!example$).+)?|[^/]*\.(?:pem|key|p12|jks|keystore))$/u;

const RULES = [
  { name: 'private key', pattern: /BEGIN (?:RSA |EC |OPENSSH |PGP )?PRIVATE KEY/gu },
  { name: 'GitHub token', pattern: /\b(?:gh[pousr]_[A-Za-z0-9]{30,}|github_pat_\w{40,})/gu },
  { name: 'AWS access key', pattern: /\bAKIA[0-9A-Z]{16}\b/gu },
  { name: 'API key', pattern: /\bsk-[A-Za-z0-9_-]{32,}/gu },
  { name: 'password in an address', pattern: /\bhttps?:\/\/[^\s/:@"'`]+:(?<value>[^\s/"'`]+)@/gu, unless: isExample },
  {
    name: 'value of a secret setting',
    pattern: /\b(?:POSTGRES_PASSWORD|APP_MASTER_KEY|AUTH_SIGNING_KEY|REFRESH_TOKEN_PEPPER|BOOTSTRAP_TOKEN|OPENAPI_PASSWORD|AUTHENTIK_TOKEN)["']?\s*[:=]\s*["']?(?<value>[\w+/-]{8,}={0,2})/gu,
    unless: isExample,
  },
  { name: 'random value', pattern: /(?<value>[\w+/-]{32,}={0,2})/gu, unless: (value, line) => !looksRandom(value) || isChecksum(value, line) },
];

/** Values that only look like secrets. Every entry has been read. */
const REVIEWED = new Map([
  ['CHANGELOG.md', 'checksum of an old release'],
  ['artifacts/SHA256SUMS', 'checksum of the bundled APK'],
  ['packages/openapi-client/generated/kotlin/.lunara-generation.json', 'checksums of generated files'],
  ['apps/android/app/src/test/java/de/lunara/app/data/backup/PortableBackupCryptoTest.kt', 'encrypted made-up backup'],
  ['apps/web/src/__tests__/backup.test.ts', 'encrypted made-up backup'],
  ['services/api/src/auth/auth.service.ts', 'hash of no password, so that unknown usernames take as long as known ones'],
]);

/** Generated from other files, which are read themselves, or a list of public checksums. */
const SKIPPED = new Set(['package-lock.json', 'docs/CODE_MAP.md', 'docs/code-map.json']);

/** The words used in documentation and the values that only exist in tests. */
function isExample(value) {
  return /^(?:app%20)?(?:password|passwort|secret|s:e@c|•+)$|^(?:replace-with|integration-only|ci-only|too-short)|^A{43}=$/u.test(value)
    || /^\$?\{/u.test(value);
}

/** Commit of a GitHub action, digest of an image or a value that the line itself calls a checksum. */
function isChecksum(value, line) {
  return /^[0-9a-f]+$/u.test(value) && /@[0-9a-f]{40}\b|sha-?256|_schema=|_revision=/iu.test(line);
}

/** Random bytes in hexadecimal or Base64. Names and paths repeat their letters too often for that. */
function looksRandom(value) {
  if (/^[0-9a-f]+$/iu.test(value)) return value.length >= 40 && entropy(value) >= 3;
  return /[a-z]/u.test(value) && /[A-Z]/u.test(value) && /\d/u.test(value) && entropy(value) >= 4.5;
}

/** Shannon entropy in bits per character. */
function entropy(value) {
  const counts = new Map();
  for (const character of value) counts.set(character, (counts.get(character) ?? 0) + 1);
  return [...counts.values()].reduce((sum, count) => sum - (count / value.length) * Math.log2(count / value.length), 0);
}

function findSecrets(path, text) {
  if (SECRET_FILE.test(path)) return [`${path}: this kind of file must not be committed`];
  return text.split('\n').flatMap((line, index) => RULES
    .filter((rule) => rule.name !== 'random value' || !REVIEWED.has(path))
    .filter((rule) => [...line.matchAll(rule.pattern)].some((match) => !rule.unless?.(match.groups?.value ?? '', line)))
    .map((rule) => `${path}:${index + 1}: ${rule.name}`));
}

function scanRepository() {
  const paths = execFileSync('git', ['ls-files', '-co', '--exclude-standard', '-z'], { cwd: repository })
    .toString().split('\0').filter(Boolean);
  return paths.filter((path) => !SKIPPED.has(path)).flatMap((path) => {
    let content;
    try {
      content = readFileSync(`${repository}/${path}`);
    } catch (error) {
      if (error.code === 'ENOENT') return []; // deleted, but not yet in a commit
      throw error;
    }
    return findSecrets(path, content.includes(0) ? '' : content.toString());
  });
}

function selfTest() {
  const random = (encoding) => createHash('sha256').update('not a secret').digest(encoding);
  const secrets = {
    'private key': `-----BEGIN ${'PRIVATE'} KEY-----`,
    'GitHub token': `token: ghp_${'a1B2'.repeat(9)}`,
    'AWS access key': `AKIA${'A1B2'.repeat(4)}`,
    'API key': `sk-${'a1b2'.repeat(8)}`,
    'password in an address': `https://alex:${'hunter2'}@lunara.example`,
    'value of a secret setting': `POSTGRES_PASSWORD=${'correct-horse'}`,
    'random value': `key = "${random('base64url')}"`,
  };
  const harmless = [
    'https://name:password@lunara.example',
    'AUTH_SIGNING_KEY=replace-with-at-least-32-random-bytes',
    `uses: actions/checkout@${random('hex').slice(0, 40)} # v7`,
    `FROM node@sha256:${random('hex')}`,
    '@Test fun aChangeToAnEntryThatAnotherDeviceDeletedIsNotRepeated2Times() {',
    'https://github.com/eliasbruno124-dev/Lunara/blob/main/docs/INSTALL.md',
  ];
  return [
    ...Object.entries(secrets).filter(([name, line]) => !findSecrets('file.txt', line).includes(`file.txt:1: ${name}`)).map(([name]) => `missed: ${name}`),
    ...harmless.filter((line) => findSecrets('file.txt', line).length > 0).map((line) => `false alarm: ${line}`),
    ...['.env', 'deploy/.env.production', 'upload.jks'].filter((path) => findSecrets(path, '').length === 0).map((path) => `missed file: ${path}`),
    ...['.env.example', 'docs/keyboard.md'].filter((path) => findSecrets(path, '').length > 0).map((path) => `false alarm: ${path}`),
  ];
}

const problems = process.argv.includes('--self-test') ? selfTest() : scanRepository();
if (problems.length > 0) {
  process.stderr.write(`${problems.join('\n')}\n`);
  process.exit(1);
}
process.stdout.write('No secrets found.\n');
