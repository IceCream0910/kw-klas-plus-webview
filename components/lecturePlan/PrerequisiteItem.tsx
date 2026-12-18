import styles from './LecturePlan.module.css';
const PrerequisiteItem = ({ label, value, showHr = true }: { label: string; value?: string; showHr?: boolean }) => (
    <div className="notice-item">
        <span>{label}</span> ·&nbsp;
        <span className={styles.note}>{value || "해당없음"}</span>
        {showHr && <hr className={styles.divider} />}
    </div>
);

export default PrerequisiteItem;
