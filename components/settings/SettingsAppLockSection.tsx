import type { ChangeEvent } from 'react';

interface AppLockSettings {
    enabled: boolean;
    biometric: boolean;
    hasPassword: boolean;
}
import { isDemoSession } from '../../lib/core/demoSession';
import KlasNativeBridge from '../../lib/core/klasNativeBridge';
import { useState, useEffect } from 'react';
import IonIcon from '@reacticons/ionicons';
import ToggleSwitch from '../common/ToggleSwitch';
import Spacer from '../common/spacer';

const SettingsAppLockSection = () => {
    const [isAppLockEnabled, setIsAppLockEnabled] = useState(false);
    const [isBiometricEnabled, setIsBiometricEnabled] = useState(false);
    const [hasPassword, setHasPassword] = useState(false);

    const loadSettings = async () => {
        if (KlasNativeBridge.isAvailable('getAppLockSettings')) {
            try {
                const settingsStr = await KlasNativeBridge.getAppLockSettings();
                const settings: AppLockSettings = JSON.parse(settingsStr);
                setIsAppLockEnabled(settings.enabled);
                setIsBiometricEnabled(settings.biometric);
                setHasPassword(settings.hasPassword);
            } catch (e) {
                console.error("Failed to load app lock settings", e);
            }
        }
    };

    useEffect(() => {
        // 초기 설정 불러오기
        loadSettings();

        // Android에서 생체인증 설정 결과를 받아오는 콜백
        window.onBiometricSettingChanged = (enabled) => {
            setIsBiometricEnabled(enabled);
        };

        // 앱 잠금 설정 화면(LockActivity)에서 돌아왔을 때 상태 갱신
        const handleVisibilityChange = () => {
            if (!document.hidden) {
                loadSettings();
            }
        };
        document.addEventListener("visibilitychange", handleVisibilityChange);
        const demoSettingsChanged = () => { if (isDemoSession()) loadSettings(); };
        window.addEventListener('klas-demo-settings-changed', demoSettingsChanged);

        return () => {
            delete window.onBiometricSettingChanged;
            window.removeEventListener('klas-demo-settings-changed', demoSettingsChanged);
            document.removeEventListener("visibilitychange", handleVisibilityChange);
        };
    }, []);

    const handleAppLockToggle = (e: ChangeEvent<HTMLInputElement>) => {
        const checked = e.target.checked;
        setIsAppLockEnabled(checked);
        if (KlasNativeBridge.isAvailable('setAppLockEnabled')) {
            KlasNativeBridge.setAppLockEnabled(checked);
        }
    };

    const handleBiometricToggle = (e: ChangeEvent<HTMLInputElement>) => {
        const checked = e.target.checked;
        setIsBiometricEnabled(checked); // Optimistic update
        if (KlasNativeBridge.isAvailable('setBiometricEnabled')) {
            KlasNativeBridge.setBiometricEnabled(checked);
        }
    };

    const handleChangePassword = () => {
        if (KlasNativeBridge.isAvailable('setAppLockPassword')) {
            KlasNativeBridge.setAppLockPassword();
        }
    };

    return (
        <>
            <Spacer y={10} />
            <ToggleSwitch
                id="app-lock-switch"
                label="앱 잠금 사용"
                checked={isAppLockEnabled}
                onChange={handleAppLockToggle}
                className="tw:[margin:0_10px]"
            />

            {isAppLockEnabled && (
                <>
                    <button
                        type="button"
                        className="tw:flex tw:justify-between tw:items-center"
                        onClick={handleChangePassword}
                    >
                        <span>{hasPassword ? '앱 비밀번호 변경' : '앱 비밀번호 설정'}</span>
                        <span className="tw:opacity-80 tw:text-[14px]">
                            <IonIcon name="chevron-forward-outline" />
                        </span>
                    </button>

                    <ToggleSwitch
                        id="biometric-switch"
                        label="생체인증 사용"
                        checked={isBiometricEnabled}
                        onChange={handleBiometricToggle}
                        className="tw:[margin:0_10px] tw:[padding:5px_0_0_0]"
                    />
                </>
            )}
        </>
    );
};

export default SettingsAppLockSection;
