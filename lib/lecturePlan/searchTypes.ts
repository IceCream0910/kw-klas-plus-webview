export interface PlanSearchFilters {
    name: string;
    professor: string;
    selectedGwamok: string;
    selectedHakgwa: string;
    isMy: boolean;
}

export interface PlanDepartment {
    classCode: string;
    openMajorName: string;
}

export interface PlanOption {
    code: string;
    codeName1: string;
}

export interface LecturePlanSearchResult {
    thisYear: string | number;
    hakgi: string | number;
    openGwamokNo: string;
    openMajorCode: string;
    bunbanNo: string;
    openGrade: string | number;
    gwamokKname: string;
    memberName: string;
    codeName1: string;
    hakjumNum: string | number;
    sisuNum: string | number;
    summary?: string;
    closeOpt: string | null;
}
