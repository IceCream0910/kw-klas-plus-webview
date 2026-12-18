import type { CSSProperties, ReactElement } from 'react';
import type { Timetable } from '../../lib/timetable/types';
import {
    getRandomColor,
    getContrastColor,
    getNativeTimetableColor,
    calculateTimeRange,
    calculateClassDimensions
} from '../../lib/timetable/timetableHelpers';
import { SkeletonLayouts } from '../common/Skeleton';

const days = ['월', '화', '수', '목', '금'];

const TimetableRenderer = ({ timetableData, onClassClick }: { timetableData: Timetable | null; onClassClick: (subject: string, title: string) => void }) => {
    if (!timetableData) return <SkeletonLayouts.Timetable />;
    const colorMap: Record<string, string> = {};
    const flatClasses = Object.values(timetableData).flat();
    const uniqueClasses = [...new Set(flatClasses.map(item => item.title))];
    const uniqueClassesIndices = Object.fromEntries(uniqueClasses.map((title, i) => [title, i]));
    const { minStartHour, maxEndHour } = calculateTimeRange(timetableData);

    const headerCells = [
        <div key="header-empty" className="header tw:w-[20px]"></div>,
        ...days.map(day => <div key={`header-${day}`} className="header">{day}</div>)
    ];

    const timeCells: ReactElement[] = [];
    for (let hour = minStartHour; hour <= maxEndHour; hour++) {
        timeCells.push(
            <div key={`time-${hour}`} className="time">{hour}</div>
        );

        for (let day = 0; day < 5; day++) {
            timeCells.push(
                <div key={`cell-${day}-${hour}`} id={`cell-${day}-${hour}`} className="tw:h-[60px] tw:relative">
                    {flatClasses.reduce<ReactElement[]>((acc, classItem) => {
                        if (
                            classItem.day === day &&
                            parseInt(classItem.startTime.split(':')[0]) === hour
                        ) {
                            const nativeColor = getNativeTimetableColor(classItem.color);
                            if (!nativeColor && !colorMap[classItem.title]) {
                                colorMap[classItem.title] = getRandomColor(uniqueClassesIndices[classItem.title], uniqueClasses.length);
                            }

                            const { topOffset, height } = calculateClassDimensions(classItem);
                            const colorStyle: CSSProperties & Partial<Record<`--class-${string}`, string>> = nativeColor ? {
                                '--class-light-background': nativeColor.light.background,
                                '--class-light-text': nativeColor.light.text,
                                '--class-dark-background': nativeColor.dark.background,
                                '--class-dark-text': nativeColor.dark.text
                            } : {
                                backgroundColor: colorMap[classItem.title],
                                color: getContrastColor(colorMap[classItem.title])
                            };

                            acc.push(
                                <div
                                    key={`class-${classItem.title}-${acc.length}`}
                                    className={`class${nativeColor ? ' native-color' : ''}`}
                                    style={{
                                        top: `${topOffset}px`,
                                        height: `${height}px`,
                                        ...colorStyle
                                    }}
                                    onClick={() => onClassClick(classItem.subj, classItem.title)}
                                    role="button"
                                    tabIndex={0}
                                    aria-label={`${classItem.title}, ${classItem.startTime}부터 ${classItem.endTime}, ${classItem.info}`}
                                    onKeyDown={(event) => {
                                        if (event.key === 'Enter' || event.key === ' ') {
                                            event.preventDefault();
                                            onClassClick(classItem.subj, classItem.title);
                                        }
                                    }}
                                >
                                    <div><b>{classItem.title}</b></div>
                                    <div>{classItem.info}</div>
                                </div>
                            );
                        }
                        return acc;
                    }, [])}
                </div>
            );
        }
    }

    const weekendClasses = flatClasses.reduce<ReactElement[]>((acc, classItem) => {
        if (classItem.day >= 5) {
            acc.push(
                <div
                    key={`weekend-${acc.length}`}
                    className="weekend-class"
                    onClick={() => onClassClick(classItem.subj, classItem.title)}
                    role="button"
                    tabIndex={0}
                    onKeyDown={(event) => {
                        if (event.key === 'Enter' || event.key === ' ') {
                            event.preventDefault();
                            onClassClick(classItem.subj, classItem.title);
                        }
                    }}
                >
                    <div><b>{classItem.title}</b></div>
                </div>
            );
        }
        return acc;
    }, []);

    return (
        <div className="tw:[margin:0_-15px]">
            <div className="timetable">
                {headerCells}
                {timeCells}
            </div>
            <div className="weekend-classes">
                {weekendClasses}
            </div>
        </div>
    );
};

export default TimetableRenderer;
