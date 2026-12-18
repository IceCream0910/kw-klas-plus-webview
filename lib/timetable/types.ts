export interface TimetableColor {
    palette: string;
    slot: number;
    light: { background: string; text: string };
    dark: { background: string; text: string };
}

export interface TimetableClass {
    title: string;
    info: string;
    subj: string;
    day: number;
    startTime: string;
    endTime: string;
    color?: TimetableColor | null;
}

export type Timetable = Record<string, TimetableClass[]>;

export type TimetableStatus =
    | { type: 'no_class_weekend' | 'no_class_today' | 'no_more_classes'; message: string }
    | { type: 'ongoing_class'; message: string; classInfo: TimetableClass }
    | { type: 'upcoming_class'; message: string; classInfo: TimetableClass; buildingName: string };
