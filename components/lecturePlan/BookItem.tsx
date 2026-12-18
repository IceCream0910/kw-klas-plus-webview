import styles from './LecturePlan.module.css';
const BookItem = ({ type, bookName, writeName, companyName, printYear, showHr = true }: { type: string; bookName?: string; writeName?: string; companyName?: string; printYear?: string | number; showHr?: boolean }) => {
    if (!bookName) return null;

    return (
        <div className="notice-item">
            <span>{type} · <b>{bookName}</b></span><br />
            <span className={styles.smallNote}>{writeName} | {companyName}({printYear})</span>
            {showHr && <hr className={styles.divider} />}
        </div>
    );
};

export default BookItem;
