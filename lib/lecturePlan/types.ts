import type { GradeWeightData } from '../../components/lecturePlan/GradeChart';

type Flag = string | number;
type WeekField = `week${number}${'Lecture' | 'Bigo' | 'Subs'}`;
type StudyResultField = `reflectPer${number}` | `studyResultShort${number}` | `result${number}`;

export interface LecturePlanCore extends GradeWeightData {
    gwamokKname?: string;
    codeName1?: string;
    openGwamokNo?: string;
    openMajorCode?: string;
    openGrade?: Flag;
    bunbanNo?: string;
    openCode?: Flag;
    summary?: string;
    gwamokAble?: string;
    purpose?: string;
    gitaDetail?: string;
    preGwamok?: string;
    pairGwamok?: string;
    postGwamok?: string;
    bookName?: string;
    writeName?: string;
    companyName?: string;
    printYear?: string | number;
    book1Name?: string;
    write1Name?: string;
    company1Name?: string;
    print1Year?: string | number;
    book2Name?: string;
    write2Name?: string;
    company2Name?: string;
    print2Year?: string | number;
    book3Name?: string;
    write3Name?: string;
    company3Name?: string;
    print3Year?: string | number;
    cqiNow?: string;
    cqiSummary?: string;
    weekGita?: string;
    memberName?: string;
    jikgeubName?: string;
    telNo?: string;
    hpNo?: string;
    addinfoemail?: string;
    hakjumNum?: Flag;
    sisuNum?: Flag;
    getScore1?: Flag;
    getScore2?: Flag;
    getScore3?: Flag;
    englishBiyul?: Flag;
    frnBiyul?: Flag;
    engOpt?: string;
    frnOpt?: string;
    onlineOpt?: string;
    blendedOpt?: string;
    face100Opt?: string;
    faceliveOpt?: string;
    facerecOpt?: string;
    faceliverecOpt?: string;
    recliveOpt?: string;
    live100Opt?: string;
    rec100Opt?: string;
    tblOpt?: Flag;
    pblOpt?: Flag;
    seminarOpt?: Flag;
    typeSmall?: Flag;
    typeFusion?: Flag;
    typeTeam?: Flag;
    typeWork?: Flag;
    typeForeigner?: Flag;
    typeElearn?: Flag;
    typeExperiment?: Flag;
    typeJibjung?: Flag;
}

export type LecturePlanDetails = LecturePlanCore & Partial<Record<WeekField | StudyResultField, string>>;

export interface LectureTime {
    dayname1: string;
    timeNo1: Flag;
    locHname: string;
}

export interface Instructor {
    name: string;
    astntemail?: string;
}

export interface LectureEnrollment {
    currentNum?: number | string;
}

export interface NormalizedLecturePlan {
    lecturePlan: LecturePlanDetails[];
    lectureTime: LectureTime[];
    lectureAssistant: Instructor[];
    lectureTeam: Instructor[];
    lectureEngineerCourse: { engOpt: string }[];
    lecturePlanTab4: unknown[];
    lecturePrerequisite: { beforeGwamokKname: string }[];
    lecturePlanTab6: unknown[];
    lectureStdCrtNum: LectureEnrollment;
}
