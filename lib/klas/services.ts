import { KLAS } from '../core/klas';
import { isNativeFeatureCompatible } from '../core/nativeApp';
import { aggregateLecturePlan, aggregateLectureNotices, type LecturePlanResponse, type LectureNoticesResponse } from './aggregates';
async function legacyService<T>(url: string, payload: unknown): Promise<T> {
    const response = await fetch(url, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(payload) });
    if (!response.ok) throw new Error(`HTTP error! status: ${response.status}`);
    return response.json();
}
export function loadLecturePlan(token: string, subj: string) {
    return isNativeFeatureCompatible('klasApi') ? aggregateLecturePlan(KLAS, token, subj) : legacyService<LecturePlanResponse>('/api/lecturePlan', { token, subj });
}
export function loadLectureNotices(token: string, all = false) {
    return isNativeFeatureCompatible('klasApi') ? aggregateLectureNotices(KLAS, token, all) : legacyService<LectureNoticesResponse>('/api/lectureNotice', { token, all });
}
