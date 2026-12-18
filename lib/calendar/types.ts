export interface CalendarEventFields {
    title?: string;
    typeNm: string;
    place?: string | null;
    subj?: string;
    subjNm?: string;
    content?: string;
    schdulId?: string | number;
    schdulColor?: string;
    year?: string | number;
    hakgi?: string | number;
    bunban?: string;
    gwamokKname?: string;
    stimeHour?: string | number;
    stimeMin?: string | number;
    etimeHour?: string | number;
    etimeMin?: string | number;
    startTime?: string;
    endTime?: string;
}

export interface KlasCalendarEvent extends CalendarEventFields {
    title: string;
    started: string;
    ended: string;
}

export interface CalendarEvent extends CalendarEventFields {
    start: Date;
    end: Date;
}

export interface CalendarEventInput {
    title?: string;
    place?: string | null;
    sdate?: string | Date;
    edate?: string | Date;
    stimeHour?: string | number;
    stimeMin?: string | number;
    etimeHour?: string | number;
    etimeMin?: string | number;
    schdulId?: string | number;
    schdulColor?: string;
}

export interface CalendarSlot {
    start: Date;
    end?: Date;
    slots?: Date[];
    action?: 'click' | 'select' | 'doubleClick';
}
