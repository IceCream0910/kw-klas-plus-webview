import styles from '../components/settings/SettingsPage.module.css';
import { useState, useEffect } from 'react';
import { useSettings } from '../lib/useSettings';
import { isNativeFeatureCompatible } from '../lib/core/nativeApp';
import ThemeSelector from '../components/settings/ThemeSelector';
import SettingsDeadlineNotificationSection from '../components/settings/SettingsDeadlineNotificationSection';
import SettingsMenuSection from '../components/settings/SettingsMenuSection';
import SettingsLinkSection from '../components/settings/SettingsLinkSection';
import SettingsInfoSection from '../components/settings/SettingsInfoSection';
import SettingsAppLockSection from '../components/settings/SettingsAppLockSection';
import Spacer from "../components/common/spacer";
import BottomSheet from '../components/common/BottomSheet';
import IonIcon from '@reacticons/ionicons';
import { Toaster } from 'react-hot-toast';

export default function Settings() {
  const {
    activeTheme,
    yearHakgi,
    appVersion,
    isOpenSettingsModal,
    setIsOpenSettingsModal,
  } = useSettings();

  const [isAppLockCompatible, setIsAppLockCompatible] = useState(false);

  useEffect(() => {
    setIsAppLockCompatible(isNativeFeatureCompatible("appLock"));
  }, []);

  return (
    <main className="settings-page">
      <h3 className={styles.heading}>테마</h3>
      <Spacer y={5} />
      <ThemeSelector active={activeTheme} />
      <Spacer y={30} />

      <Spacer y={5} />
      <SettingsMenuSection
        yearHakgi={yearHakgi}
     />

      <SettingsDeadlineNotificationSection />

      <Spacer y={20} />
      <hr className={styles.separator} />
      <Spacer y={20} />

      {isAppLockCompatible && (
        <>
          <h3 className={styles.heading}>앱 잠금</h3>
          <SettingsAppLockSection />
          <Spacer y={20} />
          <hr className={styles.separator} />
          <Spacer y={20} />
        </>
      )}

      <h3 className={styles.heading}>링크</h3>

      <SettingsLinkSection />

      <Spacer y={20} />
      <hr className={styles.separator} />
      <Spacer y={20} />
      <h3 className={styles.heading}>정보</h3>

      <SettingsInfoSection appVersion={appVersion} />

      <Spacer y={10} />
      <div className={styles.note}>
        <span className="tossface">⚠️</span> KLAS+는 학교의 공식 앱이 아닙니다. 불법적인 목적으로 사용 시 발생하는 불이익에 대해서 개발자는 어떠한 책임도 지지 않음을 밝힙니다.
      </div>
      <Spacer y={20} />

      <BottomSheet
        title="옵션"
        open={isOpenSettingsModal}
        onDismiss={() => { setIsOpenSettingsModal(false); }}
        draggable={false}
     >
        <BottomSheet.Close asChild>
          <div className={`tw:top-[20px] tw:right-[20px] ${styles.close}`}><IonIcon name='close'></IonIcon></div>
        </BottomSheet.Close>
        <div className='bottom-sheet'>
          <div className={`tw:max-h-[90dvh] ${styles.sheet}`}>
            {/* option content if any will go here */}
          </div>
        </div>
      </BottomSheet>
      <Toaster position="bottom-center" />
    </main>
  );
}

