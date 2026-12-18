import styles from './SearchLecturePlan.module.css';
import type { LecturePlanSearchResult } from '../../lib/lecturePlan/searchTypes';
import Spacer from '../common/spacer';
import IonIcon from '@reacticons/ionicons';
import { getLectureStatus, generateLecturePlanId } from '../../lib/lecturePlan/searchLecturePlanUtils';

const SearchResultCard = ({ item, onLecturePlanClick }: { item: LecturePlanSearchResult; onLecturePlanClick: (id: string) => void }) => {
    const status = getLectureStatus(item);
    const lectureId = generateLecturePlanId(item);

    const handleClick = () => {
        if (status.isAccessible) {
            onLecturePlanClick(lectureId);
        }
    };

    return (
        <div
            className={`${status.isAccessible ? "card" : "card non-anim"} ${styles.result}`}
            style={{ opacity: status.isAccessible ? 1 : 0.5 }}
            onClick={handleClick}
       >
            <span className={styles.title}>
                <b>
                    {item.gwamokKname}
                    {status.isClosed && "(폐강)"}
                    {status.isNotUploaded && "(미입력)"}
                </b>
            </span>&nbsp;
            <span className={styles.code}>
                ({item.openMajorCode}-{item.openGrade}-{item.openGwamokNo}-{item.bunbanNo})
            </span>
            <Spacer y={1} />
            <span>
                <IonIcon className={styles.memberIcon} name='person-outline' />
                <span className={styles.member}>
                    {item.memberName}
                </span>
            </span><br />
            <span className={styles.metadata}>
                <IonIcon className={styles.timeIcon} name='time-outline' />
                <span className={styles.time}>
                    {item.codeName1} | {item.hakjumNum}학점/{item.sisuNum}시간
                </span>
            </span>
            <Spacer y={5} />
        </div>
    );
};

export default SearchResultCard;
