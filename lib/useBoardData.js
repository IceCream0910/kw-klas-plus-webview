import { hasKlasSession } from './core/nativeApp';
import KlasNativeBridge from './core/klasNativeBridge';
import { useState, useEffect } from "react";
import { KLAS } from "./core/klas";

export const useBoardData = () => {
    const [requestData, setRequestData] = useState({
        path: null,
        token: null,
        subj: null,
        yearHakgi: null
    });

    useEffect(() => {
        const receiveData = (token, subj, yearHakgi, path) => {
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

export const useBoardList = (requestData, page) => {
    const [list, setList] = useState(null);
    const [totalPages, setTotalPages] = useState(1);

    const fetchBoardList = async (currentPage = 0) => {
        if (!requestData.path || !hasKlasSession(requestData.token) || !requestData.subj || !requestData.yearHakgi) {
            return;
        }

        try {
            const data = await KLAS(
                `https://klas.kw.ac.kr/std/lis/sport/${requestData.path}/BoardStdList.do`,
                requestData.token,
                {
                    "selectYearhakgi": requestData.yearHakgi,
                    "selectSubj": requestData.subj,
                    "selectChangeYn": "Y",
                    "currentPage": currentPage
                }
            );

            setList(data.list);
            setTotalPages(data.page.totalPages);
        } catch (error) {
            console.error(error);
        }
    };

    useEffect(() => {
        fetchBoardList(page);
    }, [page, requestData]);

    useEffect(() => {
        if (requestData.path && hasKlasSession(requestData.token) && requestData.subj && requestData.yearHakgi) {
            fetchBoardList(0);
        }
    }, [requestData]);

    return { list, totalPages };
};

export const useBoardDetail = (requestData, boardNo, masterNo) => {
    const [data, setData] = useState(null);
    const [attachment, setAttachment] = useState(null);

    useEffect(() => {
        if (!boardNo || !masterNo || !requestData.path || !hasKlasSession(requestData.token) || !requestData.subj || !requestData.yearHakgi) {
            return;
        }

        const fetchData = async () => {
            try {
                const result = await KLAS(
                    `https://klas.kw.ac.kr/std/lis/sport/${requestData.path}/BoardStdView.do`,
                    requestData.token,
                    {
                        "cmd": "select",
                        "selectYearhakgi": requestData.yearHakgi,
                        "selectSubj": requestData.subj,
                        "selectChangeYn": "Y",
                        boardNo,
                        masterNo,
                        "storageId": "CLS_BOARD"
                    }
                );
                setData(result);
            } catch (error) {
                console.error(error);
            }
        };

        fetchData();
    }, [boardNo, masterNo, requestData]);

    useEffect(() => {
        if (!data?.board?.atchFileId) return;

        const fetchAttachment = async () => {
            try {
                const result = await KLAS(
                    "https://klas.kw.ac.kr/common/file/UploadFileList.do",
                    requestData.token,
                    {
                        "attachId": data.board.atchFileId,
                        "storageId": "CLS_BOARD"
                    }
                );
                setAttachment(result);
            } catch (error) {
                console.error(error);
            }
        };

        fetchAttachment();
    }, [data]);

    return { data, attachment };
};
