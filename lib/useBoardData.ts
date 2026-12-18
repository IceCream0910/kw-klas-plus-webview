import type { BoardDetailResponse, BoardFile, BoardListResponse, BoardRequestContext } from './board/types';
import { hasKlasSession } from './core/nativeApp';
import KlasNativeBridge from './core/klasNativeBridge';
import { useState, useEffect } from "react";
import { KLAS } from "./core/klas";

export const useBoardData = () => {
    const [requestData, setRequestData] = useState<BoardRequestContext>({
        path: null,
        token: null,
        subj: null,
        yearHakgi: null
    });

    useEffect(() => {
        const receiveData: NonNullable<Window['receivedData']> = (token, subj, yearHakgi, path) => {
            if (!hasKlasSession(token) || !subj || !yearHakgi || !path) return;
            setRequestData(previous => (
                previous.path === path && previous.token === token && previous.subj === subj && previous.yearHakgi === yearHakgi
                    ? previous
                    : { path, token, subj, yearHakgi }
            ));
        };
        window.receivedData = receiveData;

        Promise.resolve().then(() => {
            if (window.receivedData === receiveData) return KlasNativeBridge.completePageLoad();
        }).catch(() => {
            console.error('게시판 초기 데이터를 요청하지 못했습니다.');
        });

        return () => {
            if (window.receivedData === receiveData) delete window.receivedData;
        };
    }, []);

    return requestData;
};

function canLoadBoard({ path, token, subj, yearHakgi }: BoardRequestContext) {
    return Boolean(path && subj && yearHakgi && hasKlasSession(token));
}

export function useBoardList(requestData: BoardRequestContext, page: number) {
    const [result, setResult] = useState<BoardListResponse | null>(null);

    useEffect(() => {
        if (!canLoadBoard(requestData)) return;

        const { path, token, yearHakgi, subj } = requestData;
        const controller = new AbortController();
        const { signal } = controller;
        KLAS<BoardListResponse>(
            `https://klas.kw.ac.kr/std/lis/sport/${path}/BoardStdList.do`,
            token,
            { selectYearhakgi: yearHakgi, selectSubj: subj, selectChangeYn: 'Y', currentPage: page },
            { signal }
        ).then(response => {
            if (!signal.aborted) setResult(response);
        }).catch(error => {
            if (!signal.aborted) console.error(error);
        });

        return () => controller.abort();
    }, [page, requestData]);

    return { list: result?.list ?? null, totalPages: result?.page.totalPages ?? 1 };
}

export function useBoardDetail(requestData: BoardRequestContext, boardNo: string | string[], masterNo: string | string[]) {
    const [data, setData] = useState<BoardDetailResponse | null>(null);
    const [attachment, setAttachment] = useState<BoardFile[] | null>(null);

    useEffect(() => {
        if (!boardNo || !masterNo || !canLoadBoard(requestData)) return;

        const { path, token, yearHakgi, subj } = requestData;
        const controller = new AbortController();
        const { signal } = controller;
        setData(null);
        setAttachment(null);

        async function loadDetail() {
            const result = await KLAS<BoardDetailResponse>(
                `https://klas.kw.ac.kr/std/lis/sport/${path}/BoardStdView.do`,
                token,
                {
                    cmd: 'select',
                    selectYearhakgi: yearHakgi,
                    selectSubj: subj,
                    selectChangeYn: 'Y',
                    boardNo,
                    masterNo,
                    storageId: 'CLS_BOARD'
                },
                { signal }
            );
            if (signal.aborted) return;
            setData(result);

            const attachId = result?.board?.atchFileId;
            if (!attachId) return;
            const files = await KLAS<BoardFile[]>(
                'https://klas.kw.ac.kr/common/file/UploadFileList.do',
                token,
                { attachId, storageId: 'CLS_BOARD' },
                { signal }
            );
            if (!signal.aborted) setAttachment(files);
        }

        loadDetail().catch(error => {
            if (!signal.aborted) console.error(error);
        });
        return () => controller.abort();
    }, [boardNo, masterNo, requestData]);

    return { data, attachment };
}
