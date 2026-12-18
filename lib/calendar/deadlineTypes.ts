export interface DeadlineItem {
    hourGap: number;
    startDate?: string | null;
}

export interface CourseDeadlines {
    name: string;
    subj: string;
    onlineLecture: DeadlineItem[];
    task: DeadlineItem[];
    teamTask: DeadlineItem[];
}
