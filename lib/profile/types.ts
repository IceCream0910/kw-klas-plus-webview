export interface AcademicProfile {
    kname?: string;
    hakgwa?: string;
    hakbun?: string;
    hakjukStatu?: string;
    [key: string]: unknown;
}

export interface StudentInfo {
    hakgwa?: string;
    fileUrl?: string;
    compNm?: string;
    [key: string]: unknown;
}

export interface ProfileData {
    data: AcademicProfile | null;
    stdInfo: StudentInfo | null;
}
