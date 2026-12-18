import { hasKlasSession } from '../core/nativeApp';
import { useState, useEffect } from 'react';
import { KLAS } from '../core/klas';

export interface RankingRecord {
    thisYear: number | string;
    hakgi: number | string;
    classOrder: number | string;
    manNum: number | string;
    applyHakjum: number | string;
    applySum: number | string;
    applyPoint: number | string;
    pcnt: number | string;
}

export const useRanking = () => {
    const [token, setToken] = useState("");
    const [rank, setRank] = useState<RankingRecord[] | null>(null);

    const [failed, setFailed] = useState(false);
    const [revision, setRevision] = useState(0);

    useEffect(() => {
        window.receiveToken = function (receivedToken) {
            if (!hasKlasSession(receivedToken)) return;
            if (receivedToken) setToken(receivedToken);
        };
        return () => { window.receiveToken = undefined; };
    }, []);

    useEffect(() => {
        if (!hasKlasSession(token)) return;

        const controller = new AbortController();
        const { signal } = controller;
        setFailed(false);
        setRank(null);
        KLAS<RankingRecord[]>("https://klas.kw.ac.kr/std/cps/inqire/StandStdList.do", token, {}, { signal })
            .then((data) => {
                if (signal.aborted) return;
                if (!Array.isArray(data)) throw new Error("Invalid ranking response");
                setRank(data);
            })
            .catch(() => {
                if (!signal.aborted) setFailed(true);
            });
        return () => controller.abort();
    }, [token, revision]);

    return { rank, failed, retry: () => setRevision(value => value + 1) };
};
