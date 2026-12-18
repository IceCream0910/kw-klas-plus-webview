import type { NormalizedLecturePlan } from './types';
export function normalizeLecturePlan(input: unknown): NormalizedLecturePlan | null {
    const values = input as Partial<NormalizedLecturePlan> | null | undefined;
    if (!Array.isArray(values?.lecturePlan) || !values.lecturePlan[0]) return null;
    const normalized = { ...values, lectureStdCrtNum: values.lectureStdCrtNum || {} };
    for (const key of ['lectureTime', 'lectureAssistant', 'lectureTeam', 'lectureEngineerCourse', 'lecturePlanTab4', 'lecturePrerequisite', 'lecturePlanTab6'] as const) {
        Object.assign(normalized, { [key]: Array.isArray(values[key]) ? values[key] : [] });
    }
    return normalized as NormalizedLecturePlan;
}
