import type { NormalizedLecturePlan } from './types';
import { normalizeLecturePlan } from './normalizeLecturePlan';
import { hasKlasSession } from '../core/nativeApp';
import { loadLecturePlan } from '../klas/services';
import { useState, useEffect } from "react";

export const useLecturePlan = () => {
    const [data, setData] = useState<NormalizedLecturePlan | null>(null);
    const [subjId, setSubjId] = useState<string | null>(null);
    const [isLoading, setIsLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);

    const loadLecturePlanData = async (token: string | null, subj: string) => {
        if (!hasKlasSession(token) || !subj) {
            setError("토큰과 과목 정보가 필요합니다.");
            setIsLoading(false);
            return;
        }

        try {
            setIsLoading(true);
            setError(null);
            setSubjId(subj);

            const result = await loadLecturePlan(token!, subj);
            const normalized = normalizeLecturePlan(result?.data);
            if (!normalized) throw new Error('LECTURE_PLAN_UNAVAILABLE');
            setData(normalized);
        } catch (err) {
            console.error("강의계획서 데이터 로드 실패:", err);
            setError("강의계획서 정보를 불러오는데 실패했습니다.");
        } finally {
            setIsLoading(false);
        }
    };

    useEffect(() => {
        window.receivedData = function (token, subj) {
            loadLecturePlanData(token, subj);
        };
    }, []);

    const refreshData = (token: string | null, subj: string) => {
        loadLecturePlanData(token, subj);
    };

    return {
        data,
        subjId,
        isLoading,
        error,
        loadLecturePlanData,
        refreshData
    };
};
