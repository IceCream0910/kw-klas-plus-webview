import styles from './AppVersion.module.css';
import KlasNativeBridge from '../../lib/core/klasNativeBridge';
import React, { useSyncExternalStore } from 'react';
import toast, { Toaster } from 'react-hot-toast';
import Spacer from '../common/spacer';

const emptySubscribe = () => () => {};

const getClientSnapshot = () => {
    if (typeof window === 'undefined') return "";
    const userAgent = navigator.userAgent;
    const versionMatch = userAgent.split('AndroidApp_v')[1];
    return versionMatch ? versionMatch.trim() : "알 수 없음";
};

const getServerSnapshot = () => "";

const handleUpdateClick = () => {
    try {
        KlasNativeBridge.openExternalPage("https://play.google.com/store/apps/details?id=com.icecream.kwklasplus")
    } catch (e) {
        toast('Play 스토어에서 업데이트 해주세요.');
    }
};

const AppVersion = ({ updater }: { updater?: boolean }) => {
    const version = useSyncExternalStore(emptySubscribe, getClientSnapshot, getServerSnapshot);

    return (
        <>
            <Toaster
                position="top-center"
           />
            {updater ?
                <>
                    {process.env.NEXT_PUBLIC_DEVELOPMENT != 'true' && version != process.env.NEXT_PUBLIC_ANDROID_LATEST_VERSION ? <>
                        <Spacer y={20} /> <button
                            type="button"
                            className={`card ${styles.update}`}

                            onClick={handleUpdateClick}
                       >
                            <div className={`tw:w-full tw:justify-between tw:content-center ${styles.updateContent}`}>
                                <b className={styles.updateTitle}>새로운 앱 업데이트가 있어요!</b>
                                <div className={`tw:top-[-8px] tw:right-[-5px] ${styles.updateBadgeBox}`}>
                                    <span
                                        className={styles.updateBadge}
                                   >업데이트</span>
                                </div>
                            </div>
                        </button>
                    </>
                        : <Spacer y={10} />}
                </>
                :
                <div className={`tw:justify-center tw:content-center tw:w-full ${styles.version}`}>
                    {
                        version == process.env.NEXT_PUBLIC_ANDROID_LATEST_VERSION ?
                            "앱이 최신 버전입니다. " : "앱이 최신 버전이 아닙니다. "
                    }
                    (v{version})
                </div>}
        </>
    );
};

export default AppVersion;
