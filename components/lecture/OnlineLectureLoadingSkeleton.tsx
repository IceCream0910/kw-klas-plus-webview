import componentStyles from './OnlineLectureLoadingSkeleton.module.css';
import styles from './OnlineLecture.module.css';

export default function OnlineLectureLoadingSkeleton() {
    return (
        <ul className={styles.list} aria-hidden="true">
            {Array.from({ length: 4 }, (_, index) => (
                <li className={styles.card} key={index}>
                    <span className={styles.details}>
                        <span className={`skeleton ${componentStyles.title}`} />
                        <span className={`skeleton ${componentStyles.meta}`} />
                        <span className={`skeleton ${componentStyles.status}`} />
                    </span>
                    <span className={`${styles.action} skeleton`} />
                </li>
            ))}
        </ul>
    );
}
