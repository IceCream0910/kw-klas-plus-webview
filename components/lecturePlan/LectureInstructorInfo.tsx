import type { Instructor, LecturePlanDetails } from '../../lib/lecturePlan/types';
import styles from './LecturePlan.module.css';
import IonIcon from '@reacticons/ionicons';
import Spacer from '../common/spacer';

const LectureInstructorInfo = ({ lecturePlan, lectureTeam, lectureAssistant }: { lecturePlan: LecturePlanDetails; lectureTeam: Instructor[]; lectureAssistant: Instructor[] }) => {
    return (
        <div className={`${`card non-anim ${styles.details}`} ${styles.instructors}`}>
            {/* 주담당 교수 */}
            <div className={`tw:justify-between ${styles.instructorRow}`}>
                <div className={styles.instructorIdentity}>
                    <h5>{lecturePlan.memberName}</h5>
                    <span className={styles.instructorRole}>{lecturePlan.jikgeubName}</span>
                </div>

                <div className={styles.instructorContacts}>
                    <span className={styles.line}>
                        <IonIcon className={styles.icon} name='call-outline' />
                        <span className={styles.value}>{lecturePlan.telNo || "비공개"}</span>
                    </span>
                    <span className={styles.line}>
                        <IonIcon className={styles.icon} name='phone-portrait-outline' />
                        <span className={styles.value}>{lecturePlan.hpNo || "비공개"}</span>
                    </span>
                    <span className={styles.line}>
                        <IonIcon className={styles.icon} name='mail-outline' />
                        <span className={styles.value}>{lecturePlan.addinfoemail || "비공개"}</span>
                    </span>
                </div>
            </div>

            <Spacer y={10} />

            {/* 팀티칭/공동교수 */}
            {lectureTeam.length > 0 && (
                <>
                    <hr className={styles.instructorDivider} />
                    <Spacer y={10} />
                    <div className={`tw:justify-between ${styles.instructorRow}`}>
                        <div className={`tw:content-center ${styles.instructorIdentity}`}>
                            <h5>{lectureTeam[0].name}</h5>
                            <span className={styles.instructorRole}>팀티칭/공동교수</span>
                        </div>
                    </div>
                </>
            )}

            {/* 담당 조교 */}
            {lectureAssistant.length > 0 && (
                <>
                    <hr className={styles.instructorDivider} />
                    <Spacer y={10} />
                    <div className={`tw:justify-between ${styles.instructorRow}`}>
                        <div className={`tw:content-center ${styles.instructorIdentity}`}>
                            <h5>{lectureAssistant[0].name}</h5>
                            <span className={styles.instructorRole}>담당조교</span>
                        </div>

                        <div className={styles.instructorContacts}>
                            <span className={styles.line}>
                                <IonIcon className={styles.icon} name='mail-outline' />
                                <span className={styles.value}>{lectureAssistant[0].astntemail}</span>
                            </span>
                        </div>
                    </div>
                </>
            )}
        </div>
    );
};

export default LectureInstructorInfo;
