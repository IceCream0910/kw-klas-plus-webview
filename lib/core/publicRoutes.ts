export const PUBLIC_ROUTES = new Set(['/', '/privacy', '/tos', '/changelog', '/download']);

export function isPublicRoute(path: string) {
  const pathname = path.split(/[?#]/, 1)[0].replace(/\/+$/, '') || '/';
  return PUBLIC_ROUTES.has(pathname);
}

export function getInAppRedirect(path: string, bridgeAvailable: boolean) {
  if (isPublicRoute(path)) return null;
  return bridgeAvailable ? null : '/';
}
