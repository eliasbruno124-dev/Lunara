import type { RefusalReason } from './types';

/** Whatever takes longer does not come any more. Left alone, a browser waits for minutes. */
export const ANSWER_TIME_MS = 30_000;

/** Lunara's own words for a refusal. */
interface Refusal {
  statusCode: number;
  message?: string | string[];
  reason?: RefusalReason;
  currentVersion?: number;
}

/** A request that did not get what it asked for. */
export class ApiError extends Error {
  /** Why the server refused a change, and which version of the entry it has instead. */
  readonly reason: RefusalReason | undefined;
  readonly currentVersion: number | undefined;

  constructor(
    /** What Lunara answered. 0 means that there is no connection, 502 and 503 that something else answered. */
    readonly status: number,
    message: string,
    { reason, currentVersion }: Partial<Refusal> = {},
  ) {
    super(message);
    this.name = 'ApiError';
    this.reason = reason;
    this.currentVersion = currentVersion;
  }
}

/** The page of a proxy in front of Lunara, or the words of an identity provider. Lunara itself has said nothing. */
export class ForeignError extends ApiError {
  constructor(readonly foreignStatus: number, readonly answer: unknown) {
    super(503, `Something other than Lunara answered with ${foreignStatus}`);
    this.name = 'ForeignError';
  }
}

/** True while the server may still accept the same request. */
export function isTemporaryFailure(error: unknown): boolean {
  return error instanceof ApiError && (error.status === 0 || error.status === 408 || error.status === 429 || error.status >= 500);
}

/** Keeps the rest of a screen alive when an extra is missing, for example on an older server. */
export async function optional<Value>(request: Promise<Value>, known: Value): Promise<Value> {
  try {
    return await request;
  } catch (error) {
    if (error instanceof ApiError && error.status !== 401) return known;
    throw error;
  }
}

/** Every refusal of Lunara repeats its status in the body. */
function isRefusal(body: unknown, status: number): body is Refusal {
  return typeof body === 'object' && body !== null && 'statusCode' in body && body.statusCode === status;
}

/** Sends one request and reads the answer. If `signal` ends it, the reason for that is thrown. */
export async function exchange<Answer>(url: URL, init: RequestInit, signal?: AbortSignal): Promise<Answer> {
  const ending = new AbortController();
  const end = () => ending.abort();
  const timer = setTimeout(end, ANSWER_TIME_MS);
  signal?.addEventListener('abort', end);
  try {
    signal?.throwIfAborted();
    const response = await fetch(url, { cache: 'no-store', redirect: 'error', ...init, signal: ending.signal });
    const answer: unknown = response.status === 204 ? undefined : await response.json().catch((error: unknown) => {
      if (response.ok || !(error instanceof SyntaxError)) throw error;
      return null;
    });
    // It may have arrived just when nobody wanted it any more.
    signal?.throwIfAborted();
    if (response.ok) return answer as Answer;
    if (!isRefusal(answer, response.status)) throw new ForeignError(response.status, answer);
    throw new ApiError(response.status, [answer.message ?? `HTTP ${response.status}`].flat().join(', '), answer);
  } catch (error) {
    signal?.throwIfAborted();
    if (error instanceof ApiError) throw error;
    if (error instanceof SyntaxError) throw new ApiError(502, 'The answer is not readable');
    // The connection failed, before or in the middle of the answer.
    throw new ApiError(0, error instanceof Error ? error.message : 'The request failed');
  } finally {
    clearTimeout(timer);
    signal?.removeEventListener('abort', end);
  }
}
