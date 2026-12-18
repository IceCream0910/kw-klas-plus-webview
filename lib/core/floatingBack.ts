import { getNativeAppFromUserAgent, isNativeFeatureCompatible } from './nativeApp';

const COMPACT_ROUTES = new Set([
  '/lectureHome', '/boardList', '/onlineLecture', '/searchLecturePlan', '/grade', '/janghak', '/ranking'
]);
const DOCUMENT_ROUTES = new Set(['/lecturePlan']);

export function installFloatingBack(view: Window) {
  view.klasEnableFloatingBack = (expectedURL) => {
    const { location, document } = view;
    const app = getNativeAppFromUserAgent(view.navigator.userAgent);
    if (view.top !== view || location.href !== expectedURL
        || !isNativeFeatureCompatible('floatingBack', app)) return null;

    const path = location.pathname;
    const widthToken = DOCUMENT_ROUTES.has(path) ? '--page-reading' : '--page-balanced';
    if (!DOCUMENT_ROUTES.has(path) && !COMPACT_ROUTES.has(path)) return null;

    const styles = view.getComputedStyle(document.documentElement);
    const maxWidth = Number.parseFloat(styles.getPropertyValue(widthToken));
    if (!Number.isFinite(maxWidth) || maxWidth < 320 || maxWidth > 2048) return null;

    document.documentElement.dataset.klasFloatingBack = path;
    return maxWidth;
  };
}

export function resetFloatingBack(url: string) {
  const { dataset } = document.documentElement;
  if (dataset.klasFloatingBack && dataset.klasFloatingBack !== new URL(url, location.href).pathname) {
    delete dataset.klasFloatingBack;
  }
}
