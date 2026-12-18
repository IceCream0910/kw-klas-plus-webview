import { useEffect, useState, type MouseEvent } from 'react';
import IonIcon from '@reacticons/ionicons';
import moment from 'moment';
import type { CalendarEvent, CalendarEventInput } from '../../lib/calendar/types';
import KlasNativeBridge from '../../lib/core/klasNativeBridge';
import BottomSheet from '../common/BottomSheet';
import ColorPicker from '../common/ColorPicker';
import Spacer from '../common/spacer';
import ToggleSwitch from '../common/ToggleSwitch';
import styles from './EventForm.module.css';

declare global {
    interface Window { setDateTime?: (date: string, isStart: boolean) => void }
}

let yearHakgi: string | undefined;

interface EventFormProps {
    event: CalendarEvent | null;
    date: Date | null;
    isOpen: boolean;
    onSave: (data: CalendarEventInput) => Promise<boolean>;
    onDelete: (data: CalendarEventInput) => Promise<boolean>;
}

export default function EventForm({ event, date, isOpen, onSave, onDelete }: EventFormProps) {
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


    const handleSubmit = async (e: MouseEvent<HTMLButtonElement>) => {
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


    const handleNativeDateTimePicker = (isStart: boolean) => {
        const currentDateTime = isStart ?
            moment(start).format('YYYY-MM-DDTHH:mm') :
            moment(end).format('YYYY-MM-DDTHH:mm');

        KlasNativeBridge.openDateTimePicker(currentDateTime, isStart);
    };

    const formatDate = (date: Date) => {
        const days = ['일', '월', '화', '수', '목', '금', '토'];
        const d = new Date(date);
        return `${d.getMonth() + 1}월 ${d.getDate()}일 (${days[d.getDay()]})`;
    };

    const formatTime = (date: Date) => {
        return moment(date).format('h:mm A');
    };

    const handleAllDayToggle = () => {
        setIsAllDay(!isAllDay);
        if (!isAllDay) {
            setStart(moment(start).startOf('day').toDate());
            setEnd(moment(end).endOf('day').toDate());
        }
    };

    const handleDateTimeChange = (isStart: boolean, newDateTime: Date) => {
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
        <div className={styles.form}>
            <div className={`tw:max-h-[70dvh] ${styles.formScroll}`}>
                <div className={`tw:justify-between ${styles.formHeader}`}>
                    <div className={styles.formTitleGroup}>
                        {event && event.typeNm == "개인일정" && (
                            <div className={`tw:justify-start ${styles.formTitleGroup}`}>
                                <div
                                    onClick={() => setIsColorPickerOpen(true)}
                                    className={styles.colorInput}
                                    style={{ backgroundColor: color }}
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
                                className={styles.titleInput}
                            />
                        ) : (
                            <h2 onClick={(event && event.typeNm == "개인일정") ? handleTitleClick : undefined} className={styles.formTitle}>
                                {title || '제목 입력'}
                            </h2>
                        )}
                    </div>

                    {event && event.typeNm == "개인일정" && event.schdulId && (
                        <button type="button" onClick={() => onDelete(event)} className={styles.deleteButton}>
                            <IonIcon className={styles.deleteIcon} name="trash-outline" />
                        </button>
                    )}
                </div>

                {errorMessage && (
                    <div className={styles.formError}>{errorMessage}</div>
                )}

                <Spacer y={20} />
                <div className={styles.timeSelector}>
                    {event && event.typeNm == "개인일정" && (
                        <div className={styles.timeSelectorHeader}>
                            <span>기간</span>
                            <ToggleSwitch
                                label="하루 종일"
                                checked={isAllDay}
                                onChange={handleAllDayToggle}
                                id="all-day-toggle"
                                scale={0.7}
                                className={styles.allDaySwitch}
                            />
                        </div>)}
                    <div className={styles.dateTimeInputs}>
                        <div className={styles.dateTimeInput} onClick={() => {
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
                                    className={styles.dateTimeEditor}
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
                        <span className={styles.dateTimeSeparator}>{'>'}</span>
                        <div className={styles.dateTimeInput} onClick={() => {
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
                                    className={styles.dateTimeEditor}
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
                        if (yearHakgi != null && yearHakgi != `${event!.year},${event!.hakgi}`) {
                            alert('시간표 탭에서 선택되어 있는 학기와 일치하는 강의만 조회할 수 있습니다.' + yearHakgi + " " + `${event!.year},${event!.hakgi}`);
                            return;
                        }
                        KlasNativeBridge.openLectureActivity(place, event!.title!.split("::")[0].replace("[과제] ", "").trim())
                    }}>해당 강의 홈으로 이동 →</button>
                </>) : event && event.typeNm == "개인일정" && (
                    <input
                        type="text"
                        value={place}
                        onChange={(e) => setPlace(e.target.value)}
                        placeholder="메모"
                        className={styles.input}
                    />
                )
                }
            </div>

            <div className='bottom-sheet-footer'>
                {event && event.typeNm == "개인일정" ? (<>
                    <BottomSheet.Close asChild>
                        <button type="button">취소</button>
                    </BottomSheet.Close>
                    <button type="submit" disabled={isSubmitting} onClick={handleSubmit} className={styles.primaryButton}>{isSubmitting ? '저장 중...' : '저장'}</button>
                </>) : (<>
                    <BottomSheet.Close asChild>
                        <button type="button">닫기</button>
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
