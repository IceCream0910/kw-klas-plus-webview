import './demoSession';
import type { NativeBridgeMethods, NativeMessageTransport } from './nativeBridgeTypes';

interface PendingRequest {
    resolve: (result: unknown) => void;
    reject: (reason: unknown) => void;
    timeoutId: number;
    methodName: string;
    args: unknown[];
}

interface NativeResponse {
    id?: string;
    version?: number;
    ok?: boolean;
    error?: { code?: string };
    result?: unknown;
}

const getLegacyAndroidBridge = () => {
    if (typeof window === 'undefined') {
        return undefined;
    }

    return window.Android;
};

const getNativeBridge = () => {
    if (typeof window === 'undefined') {
        return undefined;
    }

    const bridge = window.KlasNativeBridgeNative;
    return typeof bridge?.postMessage === 'function' ? bridge : undefined;
};

const NATIVE_ONLY_METHODS = new Set(['requestKlasApi', 'readKlasApiChunk', 'cancelKlasApi', 'getNotificationCapabilities', 'openDeadlineNotificationSettings', 'getDeadlineNotificationState', 'setDeadlineNotificationsEnabled', 'requestSearchData', 'setSearchOverlayOpen', 'openSearchBoard', 'openSearchAgent', 'takeSearchContext']);
const BRIDGE_VERSION = 1;
const RESPONSE_TIMEOUT_MS = 15_000;

/**
 * Bridge v1과 구 Android bridge 사이의 transport 차이를 캡슐화하는 adapter.
 *
 * 일반 사용자는 이 클래스를 직접 생성하지 않고 기본 export인
 * {@link KlasNativeBridge} singleton을 사용한다. Bridge v1 호출은 Promise를
 * 반환하며, Bridge v1이 없는 구 앱에서는 legacy 메서드 반환값을 그대로 반환한다.
 */
export class KlasNativeBridgeAdapter {
    private readonly pendingRequests = new Map<string, PendingRequest>();
    private requestSequence = 0;
    private connectedTransport: NativeMessageTransport | undefined = undefined;

    isAvailable(methodName?: string) {
        if (getNativeBridge()) {
            return true;
        }

        if (methodName !== undefined && NATIVE_ONLY_METHODS.has(methodName)) return false;

        const bridge = getLegacyAndroidBridge();

        if (!bridge) {
            return false;
        }

        return methodName === undefined || typeof bridge[methodName] === 'function';
    }

    invoke(methodName: string, ...args: unknown[]) {
        const nativeBridge = getNativeBridge();

        if (nativeBridge) {
            return this.invokeNative(nativeBridge, methodName, args);
        }

        if (NATIVE_ONLY_METHODS.has(methodName)) {
            throw new Error(`KlasNativeBridge method is unavailable: ${methodName}`);
        }

        const bridge = getLegacyAndroidBridge();
        const method = bridge?.[methodName];

        if (typeof method !== 'function') {
            throw new Error(`KlasNativeBridge method is unavailable: ${methodName}`);
        }

        return method.apply(bridge, args);
    }

    createInvocationScript(methodName: string, argumentExpressions: readonly string[] = []) {
        const serializedMethodName = JSON.stringify(methodName);
        const argumentsSource = argumentExpressions.join(', ');

        return `(function () {
            var methodName = ${serializedMethodName};
            var args = [${argumentsSource}];
            var nativeBridge = window.KlasNativeBridgeNative;
            if (nativeBridge && typeof nativeBridge.postMessage === 'function') {
                nativeBridge.postMessage(JSON.stringify({
                    version: ${BRIDGE_VERSION},
                    id: 'web-script-' + Date.now().toString(36) + '-' + Math.random().toString(36).slice(2),
                    method: methodName,
                    arguments: args
                }));
                return;
            }
            if (${JSON.stringify([...NATIVE_ONLY_METHODS])}.indexOf(methodName) !== -1) return;
            var legacyBridge = window.Android;
            if (legacyBridge && typeof legacyBridge[methodName] === 'function') {
                legacyBridge[methodName].apply(legacyBridge, args);
            }
        })();`;
    }

    private invokeNative(nativeBridge: NativeMessageTransport, methodName: string, args: unknown[]): Promise<unknown> {
        this.connect(nativeBridge);

        const id = `web-${Date.now().toString(36)}-${(++this.requestSequence).toString(36)}`;
        const payload = JSON.stringify({
            version: BRIDGE_VERSION,
            id,
            method: methodName,
            arguments: args,
        });

        return new Promise((resolve, reject) => {
            const timeoutId = window.setTimeout(() => {
                this.pendingRequests.delete(id);
                reject(new Error(`KlasNativeBridge response timed out: ${methodName}`));
            }, methodName === 'requestKlasApi' ? 20_000 : RESPONSE_TIMEOUT_MS);

            this.pendingRequests.set(id, { resolve, reject, timeoutId, methodName, args });

            try {
                nativeBridge.postMessage(payload);
            } catch (error) {
                window.clearTimeout(timeoutId);
                this.pendingRequests.delete(id);
                reject(error);
            }
        });
    }

    private connect(nativeBridge: NativeMessageTransport) {
        if (this.connectedTransport === nativeBridge) {
            return;
        }

        this.connectedTransport = nativeBridge;
        nativeBridge.onmessage = (event) => this.handleMessage(event?.data);
    }

    private handleMessage(data: unknown) {
        let message: NativeResponse | null | undefined;

        try {
            message = typeof data === 'string' ? JSON.parse(data) : data as NativeResponse | null | undefined;
        } catch (error) {
            console.error('KlasNativeBridge received a malformed response:', error);
            return;
        }

        const id = message?.id;
        const pending = id ? this.pendingRequests.get(id) : undefined;

        if (!id || !pending) {
            return;
        }

        window.clearTimeout(pending.timeoutId);
        this.pendingRequests.delete(id);

        if (message?.version !== BRIDGE_VERSION || message.ok !== true) {
            const errorCode = message?.error?.code ?? 'INVALID_RESPONSE';

            if (errorCode === 'UNKNOWN_METHOD' && !NATIVE_ONLY_METHODS.has(pending.methodName)) {
                const legacyBridge = getLegacyAndroidBridge();
                const legacyMethod = legacyBridge?.[pending.methodName];

                if (typeof legacyMethod === 'function') {
                    try {
                        pending.resolve(legacyMethod.apply(legacyBridge, pending.args));
                    } catch (error) {
                        pending.reject(error);
                    }
                    return;
                }
            }

            const error = Object.assign(new Error(`KlasNativeBridge ${pending.methodName} failed: ${errorCode}`), { code: errorCode });
            pending.reject(error);
            return;
        }

        pending.resolve(message.result);
    }
}

const adapter = new KlasNativeBridgeAdapter();

/**
 * 네이티브 앱의 Bridge 함수 호출을 위한 객체
 *
 * 메서드명과 인자 순서를 변경하지 않고 네이티브 앱으로 전달하여 Bridge 함수를 호출한다.
 * `klasNativeBridge`가 없는 구 Android 앱에서는 `window.Android`로 fallback한다.
 *
 * @example
 * import KlasNativeBridge from '../lib/core/klasNativeBridge';
 *
 * KlasNativeBridge.openPage('https://klas.kw.ac.kr');
 * const settings = await KlasNativeBridge.getAppLockSettings();
 *
 */
const KlasNativeBridge = new Proxy(adapter, {
    get(target, property, receiver) {
        if (Reflect.has(target, property)) {
            const value = Reflect.get(target, property, receiver);
            return typeof value === 'function' ? value.bind(target) : value;
        }

        if (typeof property !== 'string') {
            return undefined;
        }

        return (...args: unknown[]) => target.invoke(property, ...args);
    },
}) as KlasNativeBridgeAdapter & NativeBridgeMethods;

export { KlasNativeBridge };
export default KlasNativeBridge;
