import { readFileSync } from 'node:fs';
import type { Plugin } from 'vite';
import { VitePWA } from 'vite-plugin-pwa';
import { defineConfig } from 'vitest/config';

const nodeModules = new URL('../../node_modules/', import.meta.url);
const { version } = JSON.parse(readFileSync(new URL('package.json', import.meta.url), 'utf8')) as { version: string };

/** These packages end up in the build, and each license asks for its text to travel along. */
const BUNDLED_PACKAGES = ['preact', '@fontsource-variable/schibsted-grotesk', 'workbox-core'];

function thirdPartyLicenses(): Plugin {
  return {
    name: 'third-party-licenses',
    apply: 'build',
    generateBundle() {
      const source = BUNDLED_PACKAGES
        .map((name) => `${name}\n\n${readFileSync(new URL(`${name}/LICENSE`, nodeModules), 'utf8').trim()}\n`)
        .join(`\n${'-'.repeat(80)}\n\n`);
      this.emitFile({ type: 'asset', fileName: 'licenses.txt', source });
    },
  };
}

export default defineConfig({
  base: '/',
  define: {
    __APP_VERSION__: JSON.stringify(version),
  },
  build: {
    target: 'es2022',
    // light-dark() is newer than these browsers, the build replaces it with variables.
    cssTarget: ['chrome111', 'firefox121', 'safari16.4'],
    sourcemap: false,
    // The content security policy only allows files, no data: fonts.
    assetsInlineLimit: 0,
  },
  server: {
    proxy: {
      '/api': {
        target: process.env.LUNARA_DEV_API ?? 'http://127.0.0.1:3000',
        changeOrigin: false,
      },
    },
  },
  plugins: [
    thirdPartyLicenses(),
    VitePWA({
      registerType: 'autoUpdate',
      includeAssets: ['icons/lunara.svg', 'icons/lunara-maskable.svg'],
      manifest: false,
      workbox: {
        cleanupOutdatedCaches: true,
        navigateFallback: '/index.html',
        navigateFallbackDenylist: [
          /^\/api(?:\/|$)/,
          /^\/health(?:\/|$)/,
          /^\/ready(?:\/|$)/,
          /^\/api-docs/u,
          /^\/invite(?:\/|$)/u,
          /^\/downloads(?:\/|$)/u,
          /^\/licenses\.txt$/u,
          /^\/outpost\.goauthentik\.io(?:\/|$)/u,
          /^\/\.well-known(?:\/|$)/u,
        ],
        globPatterns: ['**/*.{html,js,css,svg,png,woff2,webmanifest}'],
        runtimeCaching: [
          {
            urlPattern: ({ request, url }) =>
              request.method === 'GET' &&
              url.origin === self.location.origin &&
              !/^\/(?:api(?:\/|$)|health(?:\/|$)|ready(?:\/|$)|api-docs|invite(?:\/|$)|downloads(?:\/|$)|outpost\.goauthentik\.io(?:\/|$)|\.well-known(?:\/|$))/u.test(url.pathname),
            handler: 'StaleWhileRevalidate',
            options: {
              cacheName: 'lunara-app-shell',
              expiration: { maxEntries: 40, maxAgeSeconds: 30 * 24 * 60 * 60 },
            },
          },
        ],
      },
      devOptions: { enabled: true },
    }),
  ],
  test: {
    environment: 'node',
    include: ['src/**/*.test.{ts,tsx}'],
  },
});
