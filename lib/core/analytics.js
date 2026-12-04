export const ANALYTICS_ENABLED = process.env.NODE_ENV === 'production' && process.env.NEXT_PUBLIC_DEVELOPMENT !== 'true';
import { isDemoSession } from './demoSession';
import { getNativeAppFromUserAgent } from './nativeApp';
export async function hashIdentifier(identifier) {
  if (isDemoSession()) return null;
  if (!ANALYTICS_ENABLED || !identifier) return null;

  try {
    const response = await fetch('/api/analytics/hash-identifier', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ identifier }),
    });

    if (!response.ok) {
      console.error('Failed to fetch hashed identifier');
      return null;
    }

    const data = await response.json();
    return data.hash;
  } catch (error) {
    console.error('Error fetching hashed identifier:', error);
    return null;
  }
}

export async function identifyUser(hakbun) {
  if (isDemoSession()) return;
  if (!ANALYTICS_ENABLED || typeof window === 'undefined' || !hakbun || !window.rybbit || !window.rybbit.identify) return;
  try {
    const hashedHakbun = await hashIdentifier(hakbun);
    if (hashedHakbun) {
      const app = getNativeAppFromUserAgent();
      const traits = app ? { appPlatform: app.platform, appVersion: app.version } : undefined;
      window.rybbit.identify(hashedHakbun, traits);
    }
  } catch (e) {
    console.error("Failed to identify user", e);
  }
}
