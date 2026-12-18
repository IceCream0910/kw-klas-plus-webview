import type { NativeApp } from './nativeApp';

export interface NativeMessageTransport {
    postMessage(payload: string): void;
    onmessage?: (event: { data?: unknown } | null | undefined) => void;
}

type LegacyAndroidBridge = Record<string, ((...args: unknown[]) => unknown) | undefined>;
type NativeAction = void | Promise<void>;
type KlasRequestReceipt = { responseId: string; chunkCount: number };
export interface KlasTransportError { error: string; status?: number }

export interface DeadlineNotificationCapabilities {
    available: boolean;
    feature: string;
    schemaVersion: number;
    consentFlow: string;
    supportedMethods?: string[];
}

export interface DeadlineNotificationState {
    enabled: boolean;
    pending: boolean;
    ready: boolean;
    permission: string;
    status: string;
}

/** Methods supplied by the native app through the bridge proxy. */
export interface NativeBridgeMethods {
    performHapticFeedback(feedback: string): NativeAction;
    completePageLoad(): NativeAction;
    openPage(url: string): NativeAction;
    openExternalPage(url: string): NativeAction;
    openExternalLink(url: string): NativeAction;
    openOptionsMenu(): NativeAction;
    openWebViewBottomSheet(): NativeAction;
    closeWebViewBottomSheet(): NativeAction;
    openYearHakgiBottomSheet(): NativeAction;
    openYearHakgiSelectModal(): NativeAction;
    openLibraryQR(): NativeAction;
    openLibraryQRSettingsModal(): NativeAction;
    openLectureActivity(courseId: string, title: string): NativeAction;
    openLecturePlanPage(courseId: string): NativeAction;
    openLecturePlan(): NativeAction;
    openOnlineLecture(): NativeAction;
    requestOnlineLecture(payload: string): NativeAction;
    openQRScan(): NativeAction;
    qrCheckIn(courseId: string, title: string): NativeAction;
    requestIdCardQRValue(): NativeAction;
    openBoardList(kind: string, title: string): NativeAction;
    openBoardView(kind: string, boardNo: string, masterNo: string): NativeAction;
    openDateTimePicker(dateTime: string, isStart: boolean): NativeAction;
    closeModal(): NativeAction;
    changeTab(tab: string): NativeAction;
    changeAppTheme(theme: string): NativeAction;
    reload(): NativeAction;
    syncCalendar(): NativeAction;
    evaluate(path: string, term: string, courseId: string): NativeAction;
    evaluteKLASScript(script: string): NativeAction;
    getAppLockSettings(): string | Promise<string>;
    setAppLockPassword(): NativeAction;
    setAppLockEnabled(enabled: boolean): NativeAction;
    setBiometricEnabled(enabled: boolean): NativeAction;
    requestKlasApi(id: string, path: string, body: string): Promise<KlasRequestReceipt | KlasTransportError>;
    readKlasApiChunk(id: string, index: string): Promise<string | KlasTransportError>;
    cancelKlasApi(id: string): Promise<void>;
    getNotificationCapabilities(): Promise<DeadlineNotificationCapabilities | null>;
    openDeadlineNotificationSettings(): Promise<unknown>;
    getDeadlineNotificationState(): Promise<DeadlineNotificationState | null>;
    setDeadlineNotificationsEnabled(enabled: boolean): Promise<DeadlineNotificationState | null>;
    requestSearchData(): Promise<void>;
    setSearchOverlayOpen(open: boolean): Promise<void>;
    openSearchBoard(kind: string, term: string, courseId: string, boardNo: string, masterNo: string): Promise<void>;
    takeSearchContext(contextId: string): Promise<unknown>;
}

declare global {
    interface Window {
        Android?: LegacyAndroidBridge;
        KlasNativeBridgeNative?: NativeMessageTransport;
        __klasNativeApiApp?: NativeApp;
        __klasNativeApi?: boolean;
        __klasDemoSession?: { version: number; generation?: number };
        klasEnableFloatingBack?: (expectedURL: string) => number | null;
        receiveToken?: (token: string | null) => void;
        receivedData?: (token: string | null, subject: string, term: string, path?: string) => void;
        receiveTheme?: (theme: string | null) => void;
        receiveYearHakgi?: (term: string | null) => void;
        receiveVersion?: (version: string | null) => void;
        klasNativeNavigate?: (tab: string) => boolean;
        closeWebViewBottomSheet?: () => void;
        receiveIdCardQRValue?: (library: string | null, idCard: string | null) => void;
        receiveTimetableData?: (payload: string) => void;
        updateYearHakgiBtnText?: (label: string) => void;
        onBiometricSettingChanged?: (enabled: boolean) => void;
    }
}
