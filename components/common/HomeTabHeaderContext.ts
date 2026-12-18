import { createContext } from 'react';

interface HomeTabHeaderHosts {
    calendarHost: HTMLDivElement | null;
    titleHost: HTMLDivElement | null;
}

export default createContext<HomeTabHeaderHosts | null>(null);
