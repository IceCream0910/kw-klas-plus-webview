import KlasNativeBridge from './klasNativeBridge';
import type { DeadlineNotificationState, NativeBridgeMethods } from './nativeBridgeTypes';

type NotificationBridge = Pick<NativeBridgeMethods, 'getNotificationCapabilities' | 'getDeadlineNotificationState' | 'setDeadlineNotificationsEnabled'> & {
    isAvailable(methodName?: string): boolean;
};

export async function supportsDeadlineNotificationSettings(bridge: NotificationBridge = KlasNativeBridge) {
    if (!bridge.isAvailable('getNotificationCapabilities')) return false;
    try {
        const cap = await bridge.getNotificationCapabilities();
        return cap?.available === true && cap.feature === 'deadlineReminders' && cap.schemaVersion === 1 &&
            cap.consentFlow === 'nativePermissionSheet' &&
            ['getDeadlineNotificationState', 'setDeadlineNotificationsEnabled'].every(method => cap.supportedMethods?.includes(method));
    } catch { return false; }
}
function validate(state: DeadlineNotificationState | null) {
    if (typeof state?.enabled !== 'boolean' || typeof state?.pending !== 'boolean' || typeof state?.ready !== 'boolean') {
        throw new Error('Invalid native notification state');
    }
    if (state.status === 'OPEN_FAILED') throw new Error('Native permission sheet did not open');
    return state;
}
export async function readDeadlineNotificationState(bridge: NotificationBridge = KlasNativeBridge) {
    return validate(await bridge.getDeadlineNotificationState());
}
export async function setDeadlineNotificationsEnabled(enabled: boolean, bridge: NotificationBridge = KlasNativeBridge) {
    return validate(await bridge.setDeadlineNotificationsEnabled(enabled));
}
