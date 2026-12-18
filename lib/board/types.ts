export interface BoardRequestContext {
    path: string | null;
    token: string | null;
    subj: string | null;
    yearHakgi: string | null;
}

export interface BoardLink {
    boardNo: number | string;
    masterNo: number | string;
    title: string;
}

export interface BoardPost extends BoardLink {
    userNm: string;
    registDt: string;
    readCnt: number | string;
    sortOrdr: number | string;
    content: string;
    atchFileId?: string | number | null;
}

export interface BoardListResponse {
    list: BoardPost[];
    page: { totalPages: number };
}

export interface BoardDetailResponse {
    board?: BoardPost | null;
    boardPre?: BoardLink | null;
    boardNex?: BoardLink | null;
}

export interface BoardFile {
    fileName?: string;
    fileSize?: string | number | null;
    download: string;
}
