import { createHash } from 'node:crypto';
import { runInNewContext } from 'node:vm';
import express from 'express';
import request from 'supertest';
import { installInvitationLanding, invitationCaptureScript, invitationStyles } from './invitation-landing.js';

function capture(hash: string, storageFailure = false) {
  const messages = { opening: { hidden: true }, failed: { hidden: true } };
  const stored = new Map<string, string>();
  const replace = jest.fn();
  const replaceState = jest.fn();
  runInNewContext(invitationCaptureScript, {
    URLSearchParams,
    location: { hash, replace },
    history: { replaceState },
    sessionStorage: { setItem(key: string, value: string) {
      if (storageFailure) throw new Error('storage disabled');
      stored.set(key, value);
    } },
    document: { getElementById: (id: keyof typeof messages) => messages[id] },
  });
  return { stored, replace, replaceState, messages };
}

describe('public invitation capture before authentication', () => {
  it('stores only the invitation locally and redirects to the credential-free root', () => {
    const result = capture('#invite=abcdefgh23');
    const value = JSON.parse(result.stored.get('lunara-invitation.v1')!) as Record<string, unknown>;
    expect(value.invitationCode).toBe('ABCDEFGH23');
    expect(typeof value.capturedAt).toBe('number');
    expect(result.replaceState).toHaveBeenCalledWith(null, '', '/invite');
    expect(result.replace).toHaveBeenCalledWith('/');
    expect(result.messages).toEqual({ opening: { hidden: false }, failed: { hidden: true } });
  });

  it.each(['', '#invite=SHORT', '#invite=ABCDEFGH23&invite=ABCDEFGH24', '#invite=ABCDEFGH23&next=https://example.test', '#invite=%3Cscript%3E'])('rejects malformed or ambiguous fragments %s', (fragment) => {
    const result = capture(fragment);
    expect(result.stored.size).toBe(0);
    expect(result.replace).not.toHaveBeenCalled();
    expect(result.messages).toEqual({ opening: { hidden: true }, failed: { hidden: false } });
  });

  it('does not lose the invitation by redirecting when browser storage is blocked', () => {
    const result = capture('#invite=ABCDEFGH23', true);
    expect(result.replace).not.toHaveBeenCalled();
    expect(result.replaceState).not.toHaveBeenCalled();
    expect(result.messages.failed.hidden).toBe(false);
  });

  it('is public, cache-free and allows nothing but its own script and styles', async () => {
    const app = express();
    installInvitationLanding(app);
    const result = await request(app).get('/invite').expect(200);
    const hashOf = (source: string) => createHash('sha256').update(source).digest('base64');
    expect(result.headers['content-security-policy']).toBe(
      `default-src 'none'; script-src 'sha256-${hashOf(invitationCaptureScript)}'; style-src 'sha256-${hashOf(invitationStyles)}'; `
        + "base-uri 'none'; form-action 'none'; frame-ancestors 'none'",
    );
    expect(result.text).toContain(`<script>${invitationCaptureScript}</script>`);
    expect(result.text).toContain(`<style>${invitationStyles}</style>`);
    expect(result.headers['cache-control']).toBe('no-store, max-age=0');
    expect(result.headers['referrer-policy']).toBe('no-referrer');
    expect(result.text).not.toContain('fetch(');
    await request(app).post('/invite').expect(404);
    await request(app).get('/invite/private').expect(404);
  });

  it.each([
    ['de-AT, de;q=0.9, en;q=0.5', 'de', 'Lunara öffnen'],
    ['en-GB, de;q=0.5', 'en', 'Open Lunara'],
    ['fr', 'en', 'Open Lunara'],
  ])('answers a browser that prefers %s in %s', async (preference, language, link) => {
    const app = express();
    installInvitationLanding(app);
    const { text } = await request(app).get('/invite').set('Accept-Language', preference).expect(200);
    expect(text).toContain(`<html lang="${language}">`);
    expect(text).toContain(link);
  });
});
