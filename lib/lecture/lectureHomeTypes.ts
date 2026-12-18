export interface AttendanceRow {
    weeklyseq?: string | number;
    dates?: string;
    pgr1?: string;
    pgr2?: string;
    pgr3?: string;
    pgr4?: string;
}

export interface CourseSubject {
    value: string;
    label: string;
    name: string;
}

export type CourseSchedule = string;

export interface LectureHomeData {
    noticeList: { title: string; boardNo: string | number; masterNo: string | number; registDt: string }[];
    cntntList: unknown[];
    atendSubList: AttendanceRow[];
    taskTop: { title: string; startdate: string; expiredate: string; submityn?: string }[];
    examTop: { papernm: string; sdates: string; edates: string; submit?: string }[];
    anQuizTop: { papernm: string; sdates: string; edates: string; submityn?: string }[];
    prjctTop: { title: string; sdates: string; edates: string; submit?: string }[];
    dscsnTop: { papernm: string; started: string; ended: string; toroncnt: string | number }[];
    cntntCmpltCnt: number;
    taskCnt: number;
    taskPrsntCnt: number;
    quizCnt: number;
    quizPrsntCnt: number;
    pdsCnt: number;
    pdsNewCnt: number;
    examCnt: number;
    examPrsntCnt: number;
    prjctCnt: number;
    prjctPrsntCnt: number;
    dscsnCnt: number;
    dscsnJoinCnt: number;
    surveyCnt: number;
    surveyPrsntCnt: number;
}
