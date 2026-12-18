import styles from '../components/calendar/CalendarPage.module.css';
import type { CalendarEvent, CalendarSlot } from '../lib/calendar/types';
import { useState, useContext, useLayoutEffect, useRef, cloneElement, Children, type CSSProperties, type ReactElement, type ReactNode, type TouchEventHandler } from 'react';
import { createPortal } from 'react-dom';
import Spacer from "../components/common/spacer";
import { Calendar, momentLocalizer } from 'react-big-calendar';
import moment from 'moment';
import BottomSheet from '../components/common/BottomSheet';
import 'react-big-calendar/lib/css/react-big-calendar.css';
import { useCalendar } from '../lib/calendar/useCalendar';
import EventForm from '../components/calendar/EventForm';
import HomeTabHeaderContext from '../components/common/HomeTabHeaderContext';

const localizer = momentLocalizer(moment);

function CalendarToolbar({ children }: { children: ReactNode }) {
    const headerHost = useContext(HomeTabHeaderContext)?.calendarHost;
    const toolbarRef = useRef<HTMLDivElement | null>(null);
    const [height, setHeight] = useState(0);

    useLayoutEffect(() => {
        if (!headerHost) return;
        const toolbar = toolbarRef.current!;
        const measure = () => setHeight(toolbar.getBoundingClientRect().height);
        measure();
        const observer = new ResizeObserver(measure);
        observer.observe(toolbar);
        return () => observer.disconnect();
    }, [headerHost]);

    const toolbar = (
        <div className="calendar-toolbar" ref={toolbarRef}>
            {children}
        </div>
    );

    return headerHost ? (
        <>
            {createPortal(toolbar, headerHost)}
            <Spacer y={height} />
        </>
    ) : toolbar;
}

const TouchCellWrapper = ({ children, value, onSelectSlot, isLoading }: { children: ReactElement<{ className?: string; style?: CSSProperties; onTouchEnd?: TouchEventHandler }>; value: Date; onSelectSlot: (slot: CalendarSlot) => void; isLoading: boolean }) => {
    const child = Children.only(children);

    const day = moment(value).day();
    const week = moment(value).week();
    const delay = (week % 6) * 0.2 + (day * 0.1);

    const style = { ...child.props.style };
    let className = child.props.className || '';

    if (isLoading) {
        style.animationDelay = `${delay}s`;
        className += ` ${styles.skeletonLoading}`;
    }

    return cloneElement(child, {
        onTouchEnd: () => {
            onSelectSlot({
                slots: [value],
                start: value,
                end: new Date(new Date(value).getTime() + 24 * 60 * 60 * 1000),
                action: "click",
            });
        },
        style,
        className
    });
};


export default function CalendarPage() {
    const {
        events,
        selectedDate,
        selectedEvent,
        isModalOpen,
        isAddingEvent,
        selectedDayEvents,
        currentMonth,
        isDaySheetOpen,
        isLoading,
        setIsDaySheetOpen,
        handleSlotSelect,
        handleEventSelect,
        handleNavigate,
        openAddEventModal,
        closeModal,
        handleSaveEvent,
        handleDeleteEvent,
    } = useCalendar();

    const handleSelectSlot = (slotInfo: CalendarSlot) => {
        handleSlotSelect(slotInfo);
    };

    const handleSelectEvent = (selectedEvent: CalendarEvent) => {
        handleEventSelect(selectedEvent);
    };

    const handlePrevMonth = () => {
        handleNavigate(currentMonth.clone().subtract(1, 'months').toDate());
    };

    const handleNextMonth = () => {
        handleNavigate(currentMonth.clone().add(1, 'months').toDate());
    };

    const handleNextDay = () => {
        const nextDay = moment(selectedDate).add(1, 'day').toDate();
        handleSlotSelect({ start: nextDay });
    };

    const handlePrevDay = () => {
        const prevDay = moment(selectedDate).subtract(1, 'day').toDate();
        handleSlotSelect({ start: prevDay });
    };

    const moveToToday = () => {
        const today = moment().toDate();
        handleNavigate(today);
        handleSlotSelect({ start: today });
    };

    const eventStyleGetter = (event: CalendarEvent) => {
        return {
            style: {
                backgroundColor: event.schdulColor == "#3a051f" ? "var(--button-background)" : event.schdulColor,
                pointerEvents: 'none' as const,
                color: event.schdulColor == "#3a051f" ? "var(--button-text)" : 'inherit',
            }
        };
    };

    const dayPropGetter = (date: Date) => {
        const isSelected = moment(date).isSame(selectedDate, 'day');
        return {
            style: {
                backgroundColor: isSelected ? 'var(--card-background)' : 'inherit',
            },
        };
    };

    return (
        <main className="calendar-page tw:[padding:0px_5px_20px_5px]" >

            <CalendarToolbar>

                <h2 className="page-heading">
                    <span>{currentMonth.format('MM월')}</span>
                    <span className="calendar-actions">
                    <button type="button" onClick={moveToToday}
                        className={styles.dateButton}>
                        오늘
                    </button>
                    <button type="button" onClick={handlePrevMonth}
                        className={styles.spacedDateButton}>
                        ←
                    </button>
                    <button type="button" onClick={handleNextMonth}
                        className={styles.dateButton}>
                        →
                    </button>
                    </span>
                </h2>
            </CalendarToolbar>
            <Spacer y={10} />
            <div className={styles.calendarContainer}>
                <Calendar
                    components={{
                        dateCellWrapper: (props) => (
                            <TouchCellWrapper {...props} onSelectSlot={handleSelectSlot} isLoading={isLoading} />
                        )
                    }}
                    localizer={localizer}
                    events={events}
                    startAccessor={(event: CalendarEvent) => event.typeNm === "과제" ? event.end : event.start}
                    endAccessor="end"
                    className={styles.calendar}
                    onSelectSlot={handleSelectSlot}
                    onSelectEvent={(event: CalendarEvent) => handleSelectSlot({ start: event.start })}
                    selectable
                    eventPropGetter={eventStyleGetter}
                    dayPropGetter={dayPropGetter}
                    views={['month']}
                    toolbar={false}
                    date={currentMonth.toDate()}
                    onNavigate={handleNavigate}
                    onDrillDown={(date: Date) => {
                        handleSelectSlot({ start: date, end: moment(date).add(1, 'day').toDate() });
                    }}
                    longPressThreshold={1}
               />
            </div>


            <Spacer y={80} />

            <BottomSheet
                open={isDaySheetOpen}
                onDismiss={() => setIsDaySheetOpen(false)}
           >
                <div className='bottom-sheet'>
                    {selectedDate && (
                        <>
                            <div >
                                <h3 className={`page-heading ${styles.dayHeading}`} >
                                    <span>{moment(selectedDate).format('YYYY년 MM월 DD일')}</span>
                                    <span className="calendar-actions">
                                    <button type="button" onClick={handlePrevDay} disabled={moment(selectedDate).isSame(currentMonth.clone().startOf('month'), 'day')}
                                        className={styles.dateButton}>
                                        ←
                                    </button>
                                    <button type="button" onClick={handleNextDay} disabled={moment(selectedDate).isSame(currentMonth.clone().endOf('month'), 'day')}
                                        className={styles.spacedDateButton}>
                                        →
                                    </button>
                                    </span>
                                </h3>
                            </div>
                            <Spacer y={25} />
                            <div className={`tw:max-h-[50vh] ${styles.eventList}`} >
                                {selectedDayEvents.length > 0 ? (
                                    selectedDayEvents.map((event, index) => (
                                        <div key={index} className={styles.eventItem} onClick={() => handleSelectEvent(event)}>
                                            <div className={styles.eventColor} style={{ backgroundColor: event.schdulColor }}></div>
                                            <div>
                                                <div>{event.title}</div>
                                                <div className={styles.eventTime}>{moment(event.start).format('HH:mm')} - {moment(event.end).format('HH:mm')}</div>
                                            </div>
                                        </div>
                                    ))
                                ) : (
                                    <p className={styles.emptyDay}>아직 아무 일정도 없어요.</p>
                                )}
                            </div>
                        </>
                    )}
                    <Spacer y={15} />
                    <button type="button" className={styles.addEvent} onClick={() => {
                        openAddEventModal();
                    }}>
                        + 일정 추가
                    </button>
                </div>

                <BottomSheet
                    className="upper-sheet"
                    open={isModalOpen}
                    onDismiss={() => { closeModal(); }}
                    nested={true}
               >
                    <EventForm
                        event={isAddingEvent ? {
                            start: moment(selectedDate).startOf('day').toDate(),
                            end: moment(selectedDate).endOf('day').toDate(),
                            typeNm: "개인일정"
                        } : selectedEvent}
                        date={selectedDate}
                        isOpen={isModalOpen}
                        onSave={handleSaveEvent}
                        onDelete={handleDeleteEvent}
                   />
                </BottomSheet>
            </BottomSheet>
        </main>
    );
}
