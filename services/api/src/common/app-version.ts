import { readFileSync } from 'node:fs';
import { join } from 'node:path';

const manifest = JSON.parse(
  readFileSync(join(__dirname, '../../package.json'), 'utf8'),
) as { version: string };

/** Version of this build. APP_VERSION may override it to label a container image. */
export const PACKAGE_VERSION = manifest.version;
