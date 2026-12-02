import { cookies } from 'next/headers';
import 'server-only';
import type { z } from 'zod';
import { ApiError, request } from './http';
import { userSchema } from './schemas';

// Server-side API access (Server Components only). BACKEND_URL is never sent to the browser.
const BACKEND_URL = (process.env.BACKEND_URL || 'http://localhost:8080').replace(/\/$/, '');
const PROXY_SECRET = process.env.BACKEND_PROXY_SECRET;

export function serverGet<S extends z.ZodType>(path: string, schema: S, headers?: Record<string, string>) {
  // The API refuses direct calls without the shared secret (src/proxy.ts adds it on the browser path).
  const proof: Record<string, string> = PROXY_SECRET ? { 'x-olvenio-proxy-secret': PROXY_SECRET } : {};
  return request(`${BACKEND_URL}/api/v1${path}`, schema, { cache: 'no-store', headers: { ...headers, ...proof } });
}

/** The logged-in user according to the backend session cookie of the current request, or null. */
export async function getSessionUser() {
  const jar = await cookies();
  if (!jar.has('OLVENIO_SESSION')) return null;
  const cookie = jar.toString();
  try {
    return await serverGet('/auth/me', userSchema, { cookie });
  } catch (e) {
    if (e instanceof ApiError && (e.status === 401 || e.status === 403)) return null;
    throw e;
  }
}
