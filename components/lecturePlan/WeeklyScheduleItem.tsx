import styles from './LecturePlan.module.css';
const WeeklyScheduleItem = ({ week, lecture, bigo, subs }: { week: string | number; lecture?: string; bigo?: string; subs?: string }) => {
    if (!lecture) return null;

    return (
        <div className="notice-item">
            <span>{week}주차 · <b>{lecture}</b></span><br />
            <span className={styles.smallNote}>{bigo}</span>
            {subs && (
                <span className={styles.smallNote}>
                    {bigo && <br />}
                    <span className={styles.makeup}>
                        강의 보강일시 및 보강방법: {subs}
                    </span>
                </span>
            )}
            <hr className={styles.divider} />
        </div>
    );
};

export default WeeklyScheduleItem;
