import IonIcon from '@reacticons/ionicons';
import styles from './BoardView.module.css';

const BoardMetadata = ({ author, registDate, readCount }: { author: string; registDate: string; readCount: number | string }) => (
    <div className={styles.metadata}>
        <div className={styles.metadataRow}>
            <IonIcon className={styles.metadataIcon} name="people-outline" aria-hidden="true" />
            <span>{author}</span>
        </div>
        <div className={styles.metadataRow}>
            <IonIcon className={styles.metadataIcon} name="time-outline" aria-hidden="true" />
            <span>{new Date(registDate).toLocaleString()}</span>
        </div>
        <div className={styles.metadataRow}>
            <IonIcon className={styles.metadataIcon} name="analytics-outline" aria-hidden="true" />
            <span>{readCount}회 조회됨</span>
        </div>
    </div>
);

export default BoardMetadata;
