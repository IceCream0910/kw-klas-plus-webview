import styles from './LecturePlan.module.css';
const StudyResultItem = ({ reflectPer, studyResultShort, result }: { reflectPer?: string | number; studyResultShort?: string; result?: string }) => {
    if (!reflectPer) return null;

    const lines = result?.split('\r\n');

    return (
        <div className={styles.result}>
            <span className={styles.resultTitle}>{studyResultShort}</span>
            <p className={styles.resultDescription}>
                {lines?.map((line, i) => (
                    <span key={i}>
                        {line}
                        {i < lines.length - 1 && <br />}
                    </span>
                ))}
            </p>
        </div>
    );
};

export default StudyResultItem;
