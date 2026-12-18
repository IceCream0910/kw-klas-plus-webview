type Identifier = string | number;
export interface OnlineLecture {
    grcode?: string;
    subj?: string;
    year?: Identifier;
    hakgi?: Identifier;
    bunban?: Identifier;
    module?: Identifier;
    lesson?: Identifier;
    oid?: Identifier;
    cntntsId?: Identifier;
    weekNo?: Identifier;
    weeklyseq?: Identifier;
    width?: Identifier;
    height?: Identifier;
    today?: string;
    sdate?: string;
    edate?: string;
    ptype?: string;
    sbjt: string;
    lrnPd?: string;
    startDate?: string;
    endDate?: string;
    starting?: string;
    learnTime?: Identifier | null;
    prog?: Identifier;
    ptime?: Identifier;
}

export type OnlineLectureFilter = 'all' | 'remaining' | 'complete';
export type OnlineLectureGroups = Record<OnlineLectureFilter, OnlineLecture[]>;
