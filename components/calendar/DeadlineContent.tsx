import styles from './DeadlineContent.module.css';
import type { DeadlineItem } from '../../lib/calendar/deadlineTypes';
import { getDeadlineColor, formatDeadline } from '../../lib/timetable/timetableUtils';

function DeadlineContent({ name, data }: { name: string; data: readonly DeadlineItem[] }) {
    if (data.length === 0) return null;

    const { hourGap } = data[0];

    if (hourGap === Infinity) {
        return (
            <span  className={`remain-none ${styles.complete}`}>
                남아있는 {name}가 없습니다!
            </span>
        );
    }

    const deadline = formatDeadline(hourGap);
    const color = getDeadlineColor(hourGap);

    return (
        <span className={`will-remain ${styles.deadline}`}>
            <b className={styles.time} style={{ color }}>{deadline}</b> {name} 총 {data.length}개
            <svg

                xmlns="http://www.w3.org/2000/svg"
                className={`ionicon tw:ml-[-7px] ${styles.arrow}`}
                viewBox="0 0 512 512"
           >
                <path
                    fill="none"
                    stroke="currentColor"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                    strokeWidth="48"
                    d="M184 112l144 144-144 144"
               />
            </svg>
        </span>
    );
}

export default DeadlineContent;
