import { isNativeFeatureCompatible } from './nativeApp';
import { klasPath, KlasApiError } from '../klas/contract';
import { nativeKlasRequest } from '../klas/nativeTransport';
import { isDemoSession } from './demoSession';

export async function KLAS<T = unknown>(url: string, token: string | null, body?: unknown, options: { signal?: AbortSignal } = {}): Promise<T> {
    const path = klasPath(url);
    if (isDemoSession()) {
        if (!isNativeFeatureCompatible('klasApi')) throw new KlasApiError('NATIVE_API_REQUIRED');
        return nativeKlasRequest<T>(path, body, { signal: options.signal });
    }
    if (isNativeFeatureCompatible('klasApi')) return nativeKlasRequest<T>(path, body, { signal: options.signal });
    if (!token) throw new KlasApiError('SESSION_REQUIRED', 401);
    const response = await fetch('/api/proxy', {
        method: 'POST', signal: options.signal,
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ url, method: 'POST', headers: { Accept: 'application/json, text/plain, */*', Cookie: `SESSION=${token};` }, body }),
    });
    if (!response.ok) throw new KlasApiError('HTTP_FAILURE', response.status);
    return response.json();
}

export async function KLAS_PAGE(url: string, options: { signal?: AbortSignal } = {}): Promise<string> {
    const path = klasPath(url);
    if (!isNativeFeatureCompatible('klasApi')) throw new KlasApiError('NATIVE_API_REQUIRED');
    return nativeKlasRequest<string>(`page:${path}`, null, { signal: options.signal });
}
