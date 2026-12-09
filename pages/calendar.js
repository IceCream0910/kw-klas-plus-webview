import KlasNativeBridge from '../lib/core/klasNativeBridge';
import React, { useState, useEffect, useContext, useLayoutEffect, useRef, cloneElement, Children } from 'react';
import { createPortal } from 'react-dom';
import Spacer from "../components/common/spacer";
import { Calendar, momentLocalizer } from 'react-big-calendar';
import moment from 'moment';
import BottomSheet from '../components/common/BottomSheet';
import 'react-big-calendar/lib/css/react-big-calendar.css';
import IonIcon from '@reacticons/ionicons';
import { useCalendar } from '../lib/calendar/useCalendar';
import ToggleSwitch from '../components/common/ToggleSwitch';
import ColorPicker from '../components/common/ColorPicker';
import HomeTabHeaderContext from '../components/common/HomeTabHeaderContext';

const localizer = momentLocalizer(moment);
var yearHakgi;

function CalendarToolbar({ children }) {
    const headerHost = useContext(HomeTabHeaderContext)?.calendarHost;
    const toolbarRef = useRef(null);
    const [height, setHeight] = useState(0);

    useLayoutEffect(() => {
        if (!headerHost) return;
        const toolbar = toolbarRef.current;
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

const TouchCellWrapper = ({ children, value, onSelectSlot, isLoading }) => {
    const child = Children.only(children);

    const day = moment(value).day();
    const week = moment(value).week();
    const delay = (week % 6) * 0.2 + (day * 0.1);

    let style = { ...child.props.style };
    let className = child.props.className || '';

    if (isLoading) {
        style.animation = 'calendar-skeleton 1.5s infinite ease-in-out';
        style.animationDelay = `${delay}s`;
        className += ' skeleton-loading';
    }

    return cloneElement(child, {
        onTouchEnd: (event) => {
            const bounds = event.target.getBoundingClientRect();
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
        token,
        events,
        selectedDate,
        selectedEvent,
        isModalOpen,
        isAddingEvent,
        selectedDayEvents,
        currentMonth,
        isDaySheetOpen,
        isLoading,
        setToken,
        setIsDaySheetOpen,
        handleSlotSelect,
        handleEventSelect,
        handleNavigate,
        openAddEventModal,
        closeModal,
        updateSelectedDayEvents,
        fetchEvents,
        handleSaveEvent,
        handleDeleteEvent,
        formatEventForForm
    } = useCalendar();

    const handleSelectSlot = (slotInfo) => {
        handleSlotSelect(slotInfo);
    };

    const handleSelectEvent = (selectedEvent) => {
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

    const eventStyleGetter = (event) => {
        return {
            style: {
                backgroundColor: event.schdulColor == "#3a051f" ? "var(--button-background)" : event.schdulColor,
                pointerEvents: 'none',
                color: event.schdulColor == "#3a051f" ? "var(--button-text)" : 'inherit',
            }
        };
    };

    const dayPropGetter = (date) => {
        const isSelected = moment(date).isSame(selectedDate, 'day');
        return {
            style: {
                backgroundColor: isSelected ? 'var(--card-background)' : 'inherit',
            },
        };
    };

    const onSelectSlot = ({ action, slots }) => {
        return false;
    };

    return (
        <main className="calendar-page" style={{ padding: '0px 5px 20px 5px' }}>
            <style>{`
                .upper-sheet [data-rsbs-backdrop],
                .upper-sheet [data-rsbs-overlay],
                .upper-sheet [data-rsbs-root]:after {
                    z-index: 99999 !important;
                }
                @keyframes calendar-skeleton {
                    0% { background-color: transparent;  margin: 1px 2px; }
                    50% { background-color: var(--card-border); opacity: 0.5;  margin: 1px 2px; }
                    100% { background-color: transparent;  margin: 1px 2px; }
                }
                .skeleton-loading {
                    pointer-events: none !important;
                }
            `}</style>

            <CalendarToolbar>

                <h2 className="page-heading">
                    <span>{currentMonth.format('MM월')}</span>
                    <span className="calendar-actions">
                    <button type="button" onClick={moveToToday}
                        style={{ float: 'right', border: '1px solid var(--card-background)', width: 'fit-content', fontSize: '14px', marginTop: '-5px', borderRadius: '20px', padding: '10px 15px' }}>
                        오늘
                    </button>
                    <button type="button" onClick={handlePrevMonth}
                        style={{ float: 'right', border: '1px solid var(--card-background)', width: 'fit-content', fontSize: '14px', marginTop: '-5px', borderRadius: '20px', padding: '10px 15px', marginRight: '10px' }}>
                        ←
                    </button>
                    <button type="button" onClick={handleNextMonth}
                        style={{ float: 'right', border: '1px solid var(--card-background)', width: 'fit-content', fontSize: '14px', marginTop: '-5px', borderRadius: '20px', padding: '10px 15px' }}>
                        →
                    </button>
                    </span>
                </h2>
            </CalendarToolbar>
            <Spacer y={10} />
            <div style={styles.calendarContainer}>
                <Calendar
                    components={{
                        dateCellWrapper: (props) => (
                            <TouchCellWrapper {...props} onSelectSlot={handleSelectSlot} isLoading={isLoading} />
                        )
                    }}
                    localizer={localizer}
                    events={events}
                    startAccessor={(event) => event.typeNm === "과제" ? event.end : event.start}
                    endAccessor="end"
                    style={styles.calendar}
                    onSelectSlot={handleSelectSlot}
                    onSelectEvent={(event) => handleSelectSlot({ start: event.start })}
                    selectable
                    eventPropGetter={eventStyleGetter}
                    dayPropGetter={dayPropGetter}
                    views={['month']}
                    toolbar={false}
                    date={currentMonth.toDate()}
                    onNavigate={(newDate) => setCurrentMonth(moment(newDate))}
                    onDrillDown={(date) => {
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
                            <div style={styles.dateHeader}>
                                <h3 className="page-heading" style={{ margin: 0 }}>
                                    <span>{moment(selectedDate).format('YYYY년 MM월 DD일')}</span>
                                    <span className="calendar-actions">
                                    <button type="button" onClick={handlePrevDay} disabled={moment(selectedDate).isSame(currentMonth.clone().startOf('month'), 'day')}
                                        style={{ float: 'right', border: '1px solid var(--card-background)', width: 'fit-content', fontSize: '14px', marginTop: '-5px', borderRadius: '20px', padding: '10px 15px' }}>
                                        ←
                                    </button>
                                    <button type="button" onClick={handleNextDay} disabled={moment(selectedDate).isSame(currentMonth.clone().endOf('month'), 'day')}
                                        style={{ float: 'right', border: '1px solid var(--card-background)', width: 'fit-content', fontSize: '14px', marginTop: '-5px', borderRadius: '20px', padding: '10px 15px', marginRight: '10px' }}>
                                        →
                                    </button>
                                    </span>
                                </h3>
                            </div>
                            <Spacer y={25} />
                            <div style={{ maxHeight: '50vh', overflowY: 'auto' }}>
                                {selectedDayEvents.length > 0 ? (
                                    selectedDayEvents.map((event, index) => (
                                        <div key={index} style={styles.eventItem} onClick={() => handleSelectEvent(event)}>
                                            <div style={{ ...styles.eventColor, backgroundColor: event.schdulColor }}></div>
                                            <div>
                                                <div>{event.title}</div>
                                                <div style={{ opacity: .6 }}>{moment(event.start).format('HH:mm')} - {moment(event.end).format('HH:mm')}</div>
                                            </div>
                                        </div>
                                    ))
                                ) : (
                                    <p style={{ margin: '20px 0' }}>아직 아무 일정도 없어요.</p>
                                )}
                            </div>
                        </>
                    )}
                    <Spacer y={15} />
                    <button type="button" style={{ background: 'var(--card-background)', width: '100%', minHeight: '52px', padding: '15px 20px', fontSize: '15px', textAlign: 'center', borderRadius: '15px', border: 'none', fontWeight: 'bold' }} onClick={() => {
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
                        onClose={() => { closeModal(); }}
                    />
                </BottomSheet>
            </BottomSheet>
        </main>
    );
}

function EventForm({ event, date, isOpen, onSave, onDelete, onClose }) {
    const [title, setTitle] = useState('');
    const [start, setStart] = useState(new Date());
    const [end, setEnd] = useState(new Date());
    const [color, setColor] = useState('#e95d5d');
    const [place, setPlace] = useState('');
    const [isAllDay, setIsAllDay] = useState(false);
    const [isEditingStart, setIsEditingStart] = useState(false);
    const [isEditingEnd, setIsEditingEnd] = useState(false);
    const [isEditingTitle, setIsEditingTitle] = useState(false);
    const [errorMessage, setErrorMessage] = useState('');
    const [isSubmitting, setIsSubmitting] = useState(false);
    const [isColorPickerOpen, setIsColorPickerOpen] = useState(false);
    const [prevIsOpen, setPrevIsOpen] = useState(isOpen);

    if (isOpen !== prevIsOpen) {
        setPrevIsOpen(isOpen);
        if (isOpen) {
            setErrorMessage('');
            setIsSubmitting(false);
            setIsAllDay(false);
            setIsEditingStart(false);
            setIsEditingEnd(false);
            setIsEditingTitle(false);
        }
    }

    useEffect(() => {
        window.setDateTime = (dateTimeStr, isStart) => {
            const newDateTime = new Date(dateTimeStr);
            handleDateTimeChange(isStart, newDateTime);
        };
    }, []);

    useEffect(() => {
        if (event) {
            setTitle(event.title || '');
            setStart(event.start || new Date());
            setEnd(event.end || new Date());
            setColor(event.schdulColor || '#e95d5d');
            setPlace(event.place || '');
        } else if (date) {
            setStart(date);
            setEnd(date);
        }
    }, [event, date]);


    const handleSubmit = async (e) => {
        e.preventDefault();
        setErrorMessage('');
        const eventData = {
            title,
            sdate: moment(start).format('YYYY-MM-DD'),
            edate: moment(end).format('YYYY-MM-DD'),
            stimeHour: isAllDay ? '00' : moment(start).format('HH'),
            stimeMin: isAllDay ? '00' : moment(start).format('mm'),
            etimeHour: isAllDay ? '23' : moment(end).format('HH'),
            etimeMin: isAllDay ? '59' : moment(end).format('mm'),
            schdulId: event ? event.schdulId : '',
            schdulColor: color,
            place,
        };

        if (eventData.title === "") {
            setErrorMessage('제목을 입력해주세요.');
            return;
        }

        if (moment(start).isAfter(end)) {
            setErrorMessage('종료 일시가 시작 일시보다 빠를 수 없습니다.');
            return;
        }

        try {
            setIsSubmitting(true);
            await onSave(eventData);
        } finally {
            setIsSubmitting(false);
        }
    };


    const handleNativeDateTimePicker = (isStart) => {
        const currentDateTime = isStart ?
            moment(start).format('YYYY-MM-DDTHH:mm') :
            moment(end).format('YYYY-MM-DDTHH:mm');

        KlasNativeBridge.openDateTimePicker(currentDateTime, isStart);
    };

    const formatDate = (date) => {
        const days = ['일', '월', '화', '수', '목', '금', '토'];
        const d = new Date(date);
        return `${d.getMonth() + 1}월 ${d.getDate()}일 (${days[d.getDay()]})`;
    };

    const formatTime = (date) => {
        return moment(date).format('h:mm A');
    };

    const handleAllDayToggle = () => {
        setIsAllDay(!isAllDay);
        if (!isAllDay) {
            setStart(moment(start).startOf('day').toDate());
            setEnd(moment(end).endOf('day').toDate());
        }
    };

    const handleDateTimeChange = (isStart, newDateTime) => {
        if (isStart) {
            setStart(newDateTime);
            setIsEditingStart(false);
        } else {
            setEnd(newDateTime);
            setIsEditingEnd(false);
        }
    };

    const handleTitleClick = () => {
        setIsEditingTitle(true);  // 제목을 클릭하면 편집 모드로 전환
    };

    const handleTitleBlur = () => {
        setIsEditingTitle(false);  // input에서 벗어나면 편집 모드 종료
    };

    return (
        <div style={styles.form}>
            <div style={{ maxHeight: '70dvh', overflow: 'scroll' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                        {event && event.typeNm == "개인일정" && (
                            <div style={{ display: 'flex', justifyContent: 'flex-start', alignItems: 'center', gap: '10px' }}>                        <div
                                onClick={() => setIsColorPickerOpen(true)}
                                style={{
                                    ...styles.colorInput,
                                    backgroundColor: color,
                                    cursor: 'pointer',
                                    border: '1px solid var(--card-border)',
                                    boxSizing: 'border-box'
                                }}
                            />
                            </div>
                        )}

                        {isEditingTitle ? (
                            <input
                                type="text"
                                value={title}
                                placeholder="제목 입력"
                                onChange={(e) => setTitle(e.target.value)}
                                onBlur={handleTitleBlur}
                                autoFocus
                                style={styles.titleInput}
                            />
                        ) : (
                            <h2 onClick={(event && event.typeNm == "개인일정") ? handleTitleClick : null} style={{ fontSize: '22px', margin: 0 }}>
                                {title || '제목 입력'}
                            </h2>
                        )}
                    </div>

                    {event && event.typeNm == "개인일정" && event.schdulId && (
                        <button type="button" onClick={() => onDelete(event)} style={styles.deleteButton}>
                            <IonIcon style={{ position: 'relative', top: '2px' }} name="trash-outline" />
                        </button>
                    )}
                </div>

                {errorMessage && (
                    <div style={{ color: 'var(--red)', fontSize: '12px', marginTop: '4px' }}>{errorMessage}</div>
                )}

                <Spacer y={20} />
                <div style={styles.timeSelector}>
                    {event && event.typeNm == "개인일정" && (
                        <div style={styles.timeSelectorHeader}>
                            <span>기간</span>
                            <ToggleSwitch
                                label="하루 종일"
                                checked={isAllDay}
                                onChange={handleAllDayToggle}
                                id="all-day-toggle"
                                scale={0.7}
                                style={{ marginLeft: 'auto' }}
                            />
                        </div>)}
                    <div style={styles.dateTimeInputs}>
                        <div style={styles.dateTimeInput} onClick={() => {
                            if (event && event.typeNm === "개인일정") {
                                try {
                                    handleNativeDateTimePicker(true);
                                } catch (e) {
                                    setIsEditingStart(true);
                                }
                            }
                        }}>
                            {isEditingStart ? (
                                <input
                                    type={isAllDay ? 'date' : 'datetime-local'}
                                    value={moment(start).format('YYYY-MM-DDTHH:mm')}
                                    onChange={(e) => handleDateTimeChange(true, new Date(e.target.value))}
                                    style={styles.dateTimeEditor}
                                    autoFocus
                                    onBlur={() => setIsEditingStart(false)}
                                />
                            ) : (
                                <>
                                    <div>{formatDate(start)}</div>
                                    {!isAllDay && <div>{formatTime(start)}</div>}
                                </>
                            )}
                        </div>
                        <span style={styles.dateTimeSeparator}>{'>'}</span>
                        <div style={styles.dateTimeInput} onClick={() => {
                            if (event && event.typeNm === "개인일정") {
                                try {
                                    handleNativeDateTimePicker(false);
                                } catch (e) {
                                    setIsEditingEnd(true);
                                }
                            }
                        }}>
                            {isEditingEnd ? (
                                <input
                                    type={isAllDay ? 'date' : 'datetime-local'}
                                    value={moment(end).format('YYYY-MM-DDTHH:mm')}
                                    onChange={(e) => handleDateTimeChange(false, new Date(e.target.value))}
                                    style={styles.dateTimeEditor}
                                    autoFocus
                                    onBlur={() => setIsEditingEnd(false)}
                                />
                            ) : (
                                <>
                                    <div>{formatDate(end)}</div>
                                    {!isAllDay && <div>{formatTime(end)}</div>}
                                </>
                            )}
                        </div>
                    </div>
                </div>

                <Spacer y={10} />

                {place.startsWith("U20") ? (<>
                    <button type="button" onClick={() => {
                        if (yearHakgi != null && yearHakgi != `${event.year},${event.hakgi}`) {
                            alert('시간표 탭에서 선택되어 있는 학기와 일치하는 강의만 조회할 수 있습니다.' + yearHakgi + " " + `${event.year},${event.hakgi}`);
                            return;
                        }
                        KlasNativeBridge.openLectureActivity(place, event.title.split("::")[0].replace("[과제] ", "").trim())
                    }}>해당 강의 홈으로 이동 →</button>
                </>) : event && event.typeNm == "개인일정" && (
                    <input
                        type="text"
                        value={place}
                        onChange={(e) => setPlace(e.target.value)}
                        placeholder="메모"
                        style={styles.input}
                    />
                )
                }
            </div>

            <div className='bottom-sheet-footer'>
                {event && event.typeNm == "개인일정" ? (<>
                    <BottomSheet.Close asChild>
                        <button type="button" style={styles.button}>취소</button>
                    </BottomSheet.Close>
                    <button type="submit" disabled={isSubmitting} onClick={handleSubmit} style={styles.primaryButton}>{isSubmitting ? '저장 중...' : '저장'}</button>
                </>) : (<>
                    <BottomSheet.Close asChild>
                        <button type="button" style={styles.button}>닫기</button>
                    </BottomSheet.Close>
                </>)
                }

            </div>
            <ColorPicker
                open={isColorPickerOpen}
                onDismiss={() => setIsColorPickerOpen(false)}
                color={color}
                onChange={setColor}
            />
        </div>
    );
}


const styles = {
    calendarContainer: {
        height: '75dvh',
    },
    calendar: {
        height: '100%',
        marginLeft: '-10px',
        marginRight: '-10px',
    },
    eventItem: {
        display: 'flex',
        alignItems: 'center',
        marginBottom: '10px',
        cursor: 'pointer',
    },
    eventColor: {
        width: '20px',
        height: '20px',
        borderRadius: '50%',
        marginRight: '10px',
    },
    form: {
        padding: '20px',
        paddingBottom: 'calc(80px + env(safe-area-inset-bottom))'
    },
    titleInput: {
        width: '100%',
        background: 'none',
        fontSize: '22px',
        fontWeight: 'bold',
        padding: 0,
        borderRadius: 0
    },
    input: {
        width: '100%',
        padding: '10px',
        marginBottom: '10px',
        border: '1px solid var(--card-border)',
        borderRadius: '15px',
    },
    colorInput: {
        width: '30px',
        height: '30px',
        padding: '5px',
        background: 'none',
        borderRadius: '50%'
    },
    arrowButton: {
        width: '30px'
    },
    deleteButton: {
        background: 'none',
        color: 'var(--red)',
        textAlign: 'right',
        float: 'right',
        width: '50px'
    },
    primaryButton: {
        backgroundColor: 'var(--button-background)',
        color: 'var(--button-text)'
    },
    timeSelector: {
        border: '1px solid var(--card-border)',
        borderRadius: '10px',
        overflow: 'hidden',
        marginBottom: '10px',
    },
    timeSelectorHeader: {
        display: 'flex',
        justifyContent: 'space-between',
        alignItems: 'center',
        padding: '10px',
        borderBottom: '1px solid var(--card-border)',
    },
    allDayToggle: {
        display: 'flex',
        alignItems: 'center'
    },
    allDayCheckbox: {
        width: '20px'
    },
    allDaySlider: {
        position: 'relative',
        display: 'inline-block',
        width: '40px',
        height: '20px',
        backgroundColor: '#ccc',
        borderRadius: '20px',
        transition: '0.4s',
        marginLeft: '10px',
    },
    dateTimeInputs: {
        display: 'flex',
        alignItems: 'center',
        padding: '10px',
    },
    dateTimeInput: {
        flex: 1,
        textAlign: 'center',
    },
    dateTimeSeparator: {
        margin: '0 10px',
    },
    hiddenInput: {
        position: 'absolute',
        opacity: 0,
        cursor: 'pointer',
    },
    dateTimeInput: {
        flex: 1,
        textAlign: 'center',
        cursor: 'pointer',
    },
    dateTimeEditor: {
        width: '100%',
        padding: '5px',
        border: '1px solid #ccc',
        borderRadius: '5px',
    },
};
