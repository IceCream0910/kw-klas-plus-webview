import type { LectureEnrollment, LecturePlanDetails, LectureTime } from '../../lib/lecturePlan/types';
import { formatCreditInfo, formatLectureTime, getLectureOperationTypes, getLectureTypes, getRemoteClassInfo } from '../../lib/lecturePlan/lecturePlanUtils';
import styles from './LecturePlan.module.css';
import IonIcon from '@reacticons/ionicons';

const LectureBasicInfo = ({ lecturePlan, lectureTime, lectureStdCrtNum }: { lecturePlan: LecturePlanDetails; lectureTime: LectureTime[]; lectureStdCrtNum: LectureEnrollment }) => {
    const remoteClass = getRemoteClassInfo(lecturePlan);
    const credit = formatCreditInfo(lecturePlan);

    return (
        <div className={styles.details}>
            {/* 강의 시간 */}
            <span className={styles.line}>
                <IonIcon className={styles.icon} name='time-outline' />
                <span className={styles.value}>
                    {formatLectureTime(lectureTime)}
                </span>
            </span><br />

            {/* 수강 인원 */}
            <span className={styles.line}>
                <IonIcon className={styles.icon} name='people-outline' />
                <span className={styles.value}>{lectureStdCrtNum.currentNum || 'N/A'}명</span>
            </span><br />

            {/* 학점/시간 */}
            <span className={styles.line}>
                <IonIcon className={styles.icon} name='layers-outline' />
                <span className={styles.value}>{lecturePlan.hakjumNum}학점/{lecturePlan.sisuNum}시간</span>
            </span><br />

            {/* 이론/실험/설계 학점 */}
            {credit && (
                <span className={styles.line}>
                    <IonIcon className={styles.icon} name='apps-outline' />
                    <span className={styles.value}>
                        {credit}
                    </span>
                    <br />
                </span>
            )}

            {/* 강의 운영 방식 */}
            <span className={styles.line}>
                <IonIcon className={styles.icon} name='desktop-outline' />
                <span className={styles.value}>
                    {remoteClass}
                    {remoteClass && ', '}
                </span>
                <span className={styles.secondary}>
                    {getLectureOperationTypes(lecturePlan)}
                </span>
            </span><br />

            {/* 강의 유형 */}
            <span className={styles.line}>
                <IonIcon className={styles.icon} name='golf-outline' />
                <span className={styles.value}>
                    {getLectureTypes(lecturePlan)}
                </span>
            </span>

            {/* 영어 강의 */}
            {lecturePlan.engOpt === "1" && (
                <span className={styles.line}>
                    <IonIcon className={styles.icon} name='text-outline' />
                    <span className={styles.value}>영어강의 {lecturePlan.englishBiyul}%</span>
                </span>
            )}

            {/* 제2외국어 강의 */}
            {lecturePlan.frnOpt === "1" && (
                <span className={styles.line}>
                    <IonIcon className={styles.icon} name='text-outline' />
                    <span className={styles.value}>제2외국어 강의 {lecturePlan.frnBiyul}%</span>
                </span>
            )}
        </div>
    );
};

export default LectureBasicInfo;
