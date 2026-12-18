import styles from './EventItem.module.css';
import type { CalendarEvent } from '../../lib/calendar/types';
import moment from 'moment';

function EventItem({ event, onClick }: { event: CalendarEvent; onClick?: (event: CalendarEvent) => void }) {
    const getEventTypeStyle = (typeNm: string) => {
        const typeColors: Record<string, string> = {
            '과제': '#b5382d',
            '시험': '#97500b',
            '수업': '#24608b',
            '기타': '#5a6366'
        };

        return {
            backgroundColor: typeColors[typeNm] || typeColors['기타'],
            color: 'white',
            padding: '2px 6px',
            borderRadius: '4px',
            fontSize: '11px',
            marginRight: '8px'
        };
    };

    const formatTime = (date: Date) => {
        return moment(date).format('HH:mm');
    };

    const formatDate = (start: Date, end: Date) => {
        const startMoment = moment(start);
        const endMoment = moment(end);

        if (startMoment.isSame(endMoment, 'day')) {
            return `${formatTime(start)} - ${formatTime(end)}`;
        } else {
            return `${startMoment.format('MM/DD')} - ${endMoment.format('MM/DD')}`;
        }
    };

    return (
        <div
            onClick={() => onClick && onClick(event)}
            role={onClick ? 'button' : undefined}
            tabIndex={onClick ? 0 : undefined}
            onKeyDown={onClick ? (keyEvent) => {
                if (keyEvent.key === 'Enter' || keyEvent.key === ' ') {
                    keyEvent.preventDefault();
                    onClick(event);
                }
            } : undefined}
            className={`tw:cursor-pointer ${styles.event}`}
       >
            <div className={styles.heading}>
                <span style={getEventTypeStyle(event.typeNm)}>
                    {event.typeNm}
                </span>
                <span className={styles.title}>
                    {event.title}
                </span>
            </div>

            <div className={styles.time}>
                {formatDate(event.start, event.end)}
            </div>

            {event.subjNm && (
                <div className={styles.subject}>
                    {event.subjNm}
                </div>
            )}
        </div>
    );
}

export default EventItem;
