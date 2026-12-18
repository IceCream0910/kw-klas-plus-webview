import styles from '../components/timetable/TimetableRenderer.module.css';
import { useTimetable } from '../lib/timetable/useTimetable';
import TimetableHeader from '../components/timetable/TimetableHeader';
import TimetableRenderer from '../components/timetable/TimetableRenderer';
import { useDocumentClass } from '../lib/core/useDocumentClass';
import Spacer from '../components/common/spacer';

export default function Timetable() {
    useDocumentClass('timetable-theme', 'root');
    const {
        timetableData,
        yearHakgiLabel,
        handleClickTimetable
    } = useTimetable();

    return (
        <>
            <TimetableHeader yearHakgiLabel={yearHakgiLabel} />
            <div className={styles.live}>
                <TimetableRenderer
                    timetableData={timetableData}
                    onClassClick={handleClickTimetable}
                />
            </div>
            <Spacer y={80} />
        </>
    );
}
