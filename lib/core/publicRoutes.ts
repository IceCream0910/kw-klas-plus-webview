export const REQUIRE_UPDATE_ROUTE = '/require-update';
export const PUBLIC_ROUTES = new Set(['/', '/privacy', '/tos', '/changelog', '/download', REQUIRE_UPDATE_ROUTE]);

export function isPublicRoute(path: string) {
  const pathname = path.split(/[?#]/, 1)[0].replace(/\/+$/, '') || '/';
  return PUBLIC_ROUTES.has(pathname);
}

export function getInAppRedirect(path: string, bridgeAvailable: boolean, supportsKlasApi: boolean) {
  if (isPublicRoute(path)) return null;
  if (!bridgeAvailable) return '/';
  return supportsKlasApi ? null : REQUIRE_UPDATE_ROUTE;
}
