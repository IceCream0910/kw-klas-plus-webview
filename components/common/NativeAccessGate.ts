import type { ReactNode } from 'react';
import { useEffect, useState } from 'react';
import { useRouter } from 'next/router';
import KlasNativeBridge from '../../lib/core/klasNativeBridge';
import { isNativeFeatureCompatible } from '../../lib/core/nativeApp';
import { getInAppRedirect, isPublicRoute } from '../../lib/core/publicRoutes';

interface NativeAccessGateProps {
  children: ReactNode;
  onNativeReady: () => void;
}

export default function NativeAccessGate({ children, onNativeReady }: NativeAccessGateProps) {
  const router = useRouter();
  const [hydrated, setHydrated] = useState(false);
  const publicPage = isPublicRoute(router.pathname);
  const bridgeAvailable = hydrated && KlasNativeBridge.isAvailable();
  const redirect = hydrated
    ? getInAppRedirect(router.pathname, bridgeAvailable, bridgeAvailable && isNativeFeatureCompatible('klasApi'))
    : null;
  const allowed = publicPage || (hydrated && redirect === null);

  useEffect(() => {
    setHydrated(true);
  }, []);

  useEffect(() => {
    if (redirect && router.isReady) void router.replace(redirect);
  }, [redirect, router]);

  useEffect(() => {
    if (allowed && bridgeAvailable) {
      onNativeReady();
    }
  }, [allowed, bridgeAvailable, onNativeReady]);

  return allowed ? children : null;
}
