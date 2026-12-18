import IonIcon from '@reacticons/ionicons';
import styles from './Pagination.module.css';

interface PaginationProps {
    currentPage: number;
    totalPages: number;
    onPrevious: () => void;
    onNext: () => void;
}

const Pagination = ({ currentPage, totalPages, onPrevious, onNext }: PaginationProps) => (
    <div className={styles.pagination}>
        <button
            type="button"
            className={styles.button}
            aria-label="이전 페이지"
            onClick={onPrevious}
            disabled={currentPage === 0}
        >
            <IonIcon name="chevron-back-outline" aria-hidden="true" />
        </button>
        <span>{currentPage + 1} / {totalPages}</span>
        <button
            type="button"
            className={styles.button}
            aria-label="다음 페이지"
            onClick={onNext}
            disabled={currentPage === totalPages - 1}
        >
            <IonIcon name="chevron-forward-outline" aria-hidden="true" />
        </button>
    </div>
);

export default Pagination;
