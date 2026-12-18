import styles from './AdvisorInfo.module.css';
import type { Advisor } from '../../lib/feedTypes';
import IonIcon from '@reacticons/ionicons';
import KlasNativeBridge from '../../lib/core/klasNativeBridge';
import { SkeletonLayouts } from '../common/Skeleton';
import Card from '../common/Card';


function AdvisorInfo({ advisor, isLoading }: { advisor: Advisor | null; isLoading?: boolean }) {
    if (isLoading) {
        return <SkeletonLayouts.AdvisorInfo />;
    }

    if (!advisor) {
        return null;
    }

    const contactItems = [
        {
            icon: 'mail-outline',
            content: advisor.email,
            isClickable: false
        },
        {
            icon: 'call-outline',
            content: advisor.telNum,
            isClickable: false
        },
        {
            icon: 'location-outline',
            content: advisor.labLocation,
            isClickable: false
        },
        {
            icon: 'time-outline',
            content: advisor.counselTime ? `상담시간: ${advisor.counselTime}` : null,
            isClickable: false
        },
        {
            icon: 'globe-outline',
            content: advisor.homepage,
            isClickable: true,
            onClick: () => KlasNativeBridge.openPage(advisor.homepage!)
        }
    ] as const;
    const activeContactItems = contactItems.filter(item => item.content);

    return (
        <Card title="책임지도교수" isAnimated={false} className={styles.card}>
            <div className={styles.heading}>
                <span className={styles.name}>
                    {advisor.kname || '정보 없음'}
                </span>
            </div>

            <div className={styles.contacts}>
                {activeContactItems.map((item, index) => (
                    <div key={index} className={styles.contact}>
                        <IonIcon name={item.icon} className={styles.icon} />
                        {item.isClickable ? (
                            <span
                                onClick={item.onClick}
                                className={`tw:cursor-pointer ${styles.link}`}
                           >
                                {item.content}
                            </span>
                        ) : (
                            <span className={styles.contactText}>
                                {item.content}
                            </span>
                        )}
                    </div>
                ))}
            </div>
        </Card>
    );
}

export default AdvisorInfo;
