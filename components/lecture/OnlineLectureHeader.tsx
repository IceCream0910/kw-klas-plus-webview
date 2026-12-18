import type { OnlineLectureFilter, OnlineLectureGroups } from '../../lib/lecture/onlineLectureTypes';
import styles from './OnlineLecture.module.css';

const filters: { key: OnlineLectureFilter; label: string }[] = [
    { key: 'all', label: '전체' },
    { key: 'remaining', label: '미완료' },
    { key: 'complete', label: '완료' }
];

export default function OnlineLectureHeader({ groups, filter, onSelectFilter }: { groups: OnlineLectureGroups | null; filter: OnlineLectureFilter; onSelectFilter: (filter: OnlineLectureFilter) => void }) {
    return (
        <header className={styles.header}>
            <div className={styles.filters} role="group" aria-label="수강 상태 필터">
                {filters.map(({ key, label }) => (
                    <button
                        key={key}
                        type="button"
                        aria-pressed={filter === key}
                        onClick={() => onSelectFilter(key)}
                    >
                        {label}
                        {groups && <span className={styles.count}>{groups[key].length}</span>}
                    </button>
                ))}
            </div>
        </header>
    );
}
