import type { Timetable } from './types';
import { useState, useEffect, useCallback } from 'react';
import { calculateClassStatus, processTimetableData } from './timetableUtils';
import { TIME_CONSTANTS } from '../core/constants';

export const useTimetableStatus = () => {
    const [timetable, setTimetable] = useState<Timetable | null>(null);
    const [statusText, setStatusText] = useState("");
    const [selectedSubj, setSelectedSubj] = useState<string | null>(null);
    const [selectedSubjName, setSelectedSubjName] = useState<string | null>(null);
    const [showClassActions, setShowClassActions] = useState(false);

    const updateTimetableStatus = useCallback((timetableData: Timetable | null) => {
        if (!timetableData) return;

        const status = calculateClassStatus(timetableData);

        setStatusText(status.message);

        switch (status.type) {
            case 'ongoing_class':
            case 'upcoming_class':
                setSelectedSubj(status.classInfo.subj);
                setSelectedSubjName(status.classInfo.title);
                setShowClassActions(true);
                break;
            default:
                setSelectedSubj(null);
                setSelectedSubjName(null);
                setShowClassActions(false);
        }
    }, []);

    const setTimetableData = useCallback((data: Timetable) => {
        const processedData = processTimetableData(data);
        setTimetable(processedData);
        updateTimetableStatus(processedData);
    }, [updateTimetableStatus]);

    useEffect(() => {
        if (!timetable) return;

        const interval = setInterval(() => {
            updateTimetableStatus(timetable);
        }, TIME_CONSTANTS.UPDATE_INTERVAL);

        return () => clearInterval(interval);
    }, [timetable, updateTimetableStatus]);

    return {
        timetable,
        statusText,
        selectedSubj,
        selectedSubjName,
        showClassActions,
        setTimetableData,
        updateTimetableStatus
    };
};
