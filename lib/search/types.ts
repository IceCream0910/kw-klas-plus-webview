export type BoardSearchKind = 'notice' | 'material';
export type LearningSearchKind = 'task' | 'teamTask' | 'onlineLecture';
export type SearchKind = BoardSearchKind | LearningSearchKind | 'school' | 'menu';
export type CompletionState = 'complete' | 'incomplete' | 'unknown';

export interface SearchCourse {
    courseId: string;
    courseName: string;
}

export interface SearchReference {
    sourceId?: string;
    boardNo?: string;
    masterNo?: string;
    url?: string;
}

export interface SearchResult {
    id: string;
    kind: SearchKind;
    title: string;
    term?: string;
    courseId?: string;
    courseName?: string;
    sourceRef?: SearchReference;
    publishedAt?: string | null;
    startsAt?: string;
    endsAt?: string;
    fetchedAt?: number;
    completionState?: CompletionState;
    stale?: boolean;
}

export type CachedSearchResult = SearchResult & { fetchedAt: number; term: string };
export interface SearchPage { items: SearchResult[]; more: boolean }

export type SearchSource =
    | { id: string; kind: 'school'; page: number }
    | (SearchCourse & { id: string; kind: BoardSearchKind; page: number });

export interface SearchBatchRequest {
    term: string;
    keyword: string;
    sources: SearchSource[];
    token?: string;
}

export type SearchOutcome =
    | (SearchPage & { id: string; status: 'success' })
    | { id: string; status: 'loginRequired' | 'failed'; errorStatus: number };

export type SearchBatchEvent = SearchOutcome & { type: 'result' };
export type NativeSearchBatch = (request: SearchBatchRequest, signal: AbortSignal, emit: (event: SearchBatchEvent) => void) => Promise<void>;

export interface SearchBoardResponse {
    list: { title: string; boardNo: number | string; masterNo: number | string; registDt?: string }[];
    page: { totalPages: number };
}

export interface SchoolSearchResponse {
    items: { title?: string; link: string | null; createdDate: string | null }[];
    more: boolean;
}

export interface SearchSnapshotBatch extends SearchCourse {
    kind: LearningSearchKind;
    status: 'success' | 'partial' | 'failed';
    fetchedAt: number;
    items: Array<Pick<SearchResult, 'title' | 'completionState' | 'startsAt' | 'endsAt'> & { sourceId: string }>;
}

export interface SearchSnapshot {
    schemaVersion: 1;
    accountScope: string;
    term: string;
    generation: number;
    batches: SearchSnapshotBatch[];
}
