import type { AuthResponse, ProblemDetail, TraceRecord } from './types';

const BASE_URL = (import.meta.env.VITE_API_BASE_URL as string | undefined) ?? '';

const TOKEN_ACCESS_KEY = 'adm_access_token';
const TOKEN_REFRESH_KEY = 'adm_refresh_token';
const USER_KEY = 'adm_user';

export class ApiError extends Error {
  status: number;
  title: string;
  correlationId: string;
  invalidFields?: Record<string, string>;

  constructor(status: number, problem: ProblemDetail, fallbackCorrId: string) {
    super(problem.detail || problem.title || `Yêu cầu thất bại (HTTP ${status})`);
    this.status = status;
    this.title = problem.title || 'Lỗi yêu cầu';
    this.correlationId = problem.correlationId || fallbackCorrId;
    this.invalidFields = problem.invalidFields;
  }
}

// Lightweight live Trace store for the footer Correlation-Id pill
let lastTrace: TraceRecord | null = null;
const traceListeners = new Set<(record: TraceRecord) => void>();

export function getLastTrace(): TraceRecord | null {
  return lastTrace;
}

export function subscribeTrace(listener: (record: TraceRecord) => void): () => void {
  traceListeners.add(listener);
  return () => traceListeners.delete(listener);
}

function recordTrace(record: TraceRecord) {
  lastTrace = record;
  traceListeners.forEach((fn) => fn(record));
}

export function generateId(prefix = 'web'): string {
  const short = typeof crypto !== 'undefined' && crypto.randomUUID
    ? crypto.randomUUID().slice(0, 12)
    : Math.random().toString(36).slice(2, 14);
  return `${prefix}-${short}`;
}

export function getStoredTokens() {
  return {
    accessToken: localStorage.getItem(TOKEN_ACCESS_KEY),
    refreshToken: localStorage.getItem(TOKEN_REFRESH_KEY),
  };
}

export function saveSession(auth: AuthResponse) {
  localStorage.setItem(TOKEN_ACCESS_KEY, auth.accessToken);
  localStorage.setItem(TOKEN_REFRESH_KEY, auth.refreshToken);
  localStorage.setItem(USER_KEY, JSON.stringify(auth.applicant));
}

export function clearSession() {
  localStorage.removeItem(TOKEN_ACCESS_KEY);
  localStorage.removeItem(TOKEN_REFRESH_KEY);
  localStorage.removeItem(USER_KEY);
}

let onSessionExpired: (() => void) | null = null;
export function setSessionExpiredHandler(handler: () => void) {
  onSessionExpired = handler;
}

let refreshPromise: Promise<string | null> | null = null;

async function attemptTokenRefresh(): Promise<string | null> {
  const { refreshToken } = getStoredTokens();
  if (!refreshToken) return null;
  if (refreshPromise) return refreshPromise;

  refreshPromise = (async () => {
    try {
      const res = await fetch(`${BASE_URL}/api/v1/auth/refresh`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'X-Correlation-Id': generateId('ref'),
        },
        body: JSON.stringify({ refreshToken }),
      });
      if (!res.ok) {
        clearSession();
        onSessionExpired?.();
        return null;
      }
      const data = (await res.json()) as AuthResponse;
      saveSession(data);
      return data.accessToken;
    } catch {
      return null;
    } finally {
      refreshPromise = null;
    }
  })();

  return refreshPromise;
}

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  body?: unknown;
  headers?: Record<string, string>;
  auth?: boolean;
  retryOn401?: boolean;
}

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = 'GET', body, headers = {}, auth = true, retryOn401 = true } = options;
  const correlationId = headers['X-Correlation-Id'] || generateId('web');
  const reqHeaders: Record<string, string> = {
    ...headers,
    'X-Correlation-Id': correlationId,
  };

  if (body !== undefined) {
    reqHeaders['Content-Type'] = 'application/json';
  }
  if (auth) {
    const { accessToken } = getStoredTokens();
    if (accessToken) {
      reqHeaders.Authorization = `Bearer ${accessToken}`;
    }
  }

  const res = await fetch(`${BASE_URL}${path}`, {
    method,
    headers: reqHeaders,
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });

  const echoedCorrId = res.headers.get('X-Correlation-Id') || correlationId;
  recordTrace({
    correlationId: echoedCorrId,
    method,
    path: path.split('?')[0],
    status: res.status,
    timestamp: new Date().toISOString(),
  });

  if (res.status === 401 && auth && retryOn401 && !path.startsWith('/api/v1/auth/')) {
    const newAccess = await attemptTokenRefresh();
    if (newAccess) {
      return apiRequest<T>(path, { ...options, retryOn401: false });
    }
  }

  if (!res.ok) {
    let problem: ProblemDetail = {};
    try {
      problem = (await res.json()) as ProblemDetail;
    } catch {
      problem = { title: res.statusText };
    }
    throw new ApiError(res.status, problem, echoedCorrId);
  }

  if (res.status === 204) {
    return undefined as T;
  }
  return (await res.json()) as T;
}
