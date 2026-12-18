export const HOME_TAB_PREFETCH_ROUTES = ['/timetableTab'];

// The Pages Router's routeLoader.prefetch() swallows fetch failures and queues loadRoute on idle.
// Track background scheduling attempts per client session, without assuming downloads completed.
const scheduledPrefetchRoutes = new Set<string>();
const inFlightRoutes = new Set<string>();

type ConnectionInfo = { saveData?: boolean; effectiveType?: string };
type PrefetchNavigator = Navigator & { connection?: ConnectionInfo; mozConnection?: ConnectionInfo; webkitConnection?: ConnectionInfo };

interface PrefetchConditions {
    env?: string;
    navigatorObj?: PrefetchNavigator;
    documentObj?: Pick<Document, 'visibilityState'>;
}

interface PrefetchOptions extends PrefetchConditions {
    router?: { prefetch(path: string): Promise<unknown> | void };
    currentPath?: string;
    routes?: readonly string[];
    idleTimeoutMs?: number;
    fallbackDelayMs?: number;
    windowObj?: Window;
}

export function shouldPrefetchHomeTabs({
    env = process.env.NODE_ENV,
    navigatorObj = typeof navigator === 'undefined' ? undefined : navigator,
    documentObj = typeof document === 'undefined' ? undefined : document,
}: PrefetchConditions = {}) {
    if (env !== 'production' || documentObj?.visibilityState === 'hidden') return false;

    const conn = navigatorObj?.connection || navigatorObj?.mozConnection || navigatorObj?.webkitConnection;
    return conn?.saveData !== true && conn?.effectiveType !== 'slow-2g' && conn?.effectiveType !== '2g';
}

export function scheduleHomeTabPrefetch({
    router,
    currentPath,
    routes = HOME_TAB_PREFETCH_ROUTES,
    idleTimeoutMs = 2000,
    fallbackDelayMs = 600,
    env,
    windowObj = typeof window === 'undefined' ? undefined : window,
    navigatorObj = windowObj?.navigator,
    documentObj = windowObj?.document,
}: PrefetchOptions = {}) {
    const conditions = { env, navigatorObj, documentObj };
    const isPending = (route: string) => !scheduledPrefetchRoutes.has(route) && !inFlightRoutes.has(route);
    const eligibleRoutes = [...new Set(routes)].filter(route => (
        typeof route === 'string' && /^\/(?!\/)[^\s\\]*$/.test(route) && route !== currentPath && isPending(route)
    ));
    if (!windowObj || !shouldPrefetchHomeTabs(conditions) || !eligibleRoutes.length || typeof router?.prefetch !== 'function') {
        return () => {};
    }

    let cancelled = false;
    let firstFrame: number | undefined;
    let secondFrame: number | undefined;
    let idleHandle: number | undefined;
    let timeoutHandle: number | undefined;

    function run() {
        if (cancelled || !shouldPrefetchHomeTabs(conditions)) return;

        for (const route of eligibleRoutes) {
            if (!isPending(route)) continue;
            inFlightRoutes.add(route);
            try {
                Promise.resolve(router!.prefetch(route))
                    .then(() => scheduledPrefetchRoutes.add(route))
                    .catch(() => {})
                    .finally(() => inFlightRoutes.delete(route));
            } catch {
                inFlightRoutes.delete(route);
            }
        }
    }

    function scheduleIdle() {
        if (cancelled) return;
        if (typeof windowObj!.requestIdleCallback === 'function') {
            idleHandle = windowObj!.requestIdleCallback(run, { timeout: idleTimeoutMs });
        } else {
            timeoutHandle = windowObj!.setTimeout(run, fallbackDelayMs);
        }
    }

    firstFrame = windowObj.requestAnimationFrame(() => {
        if (cancelled) return;
        secondFrame = windowObj.requestAnimationFrame(scheduleIdle);
    });

    return () => {
        cancelled = true;
        if (firstFrame !== undefined) windowObj.cancelAnimationFrame(firstFrame);
        if (secondFrame !== undefined) windowObj.cancelAnimationFrame(secondFrame);
        if (idleHandle !== undefined) windowObj.cancelIdleCallback?.(idleHandle);
        if (timeoutHandle !== undefined) windowObj.clearTimeout(timeoutHandle);
    };
}

export function __resetHomeTabPrefetchForTest() {
    scheduledPrefetchRoutes.clear();
    inFlightRoutes.clear();
}
