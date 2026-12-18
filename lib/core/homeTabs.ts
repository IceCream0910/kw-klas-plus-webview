export const HOME_TABS = [
    { key: 'feed', label: '피드', icon: 'newspaper-outline', href: '/feed' },
    { key: 'timetable', label: '시간표', icon: 'calendar-outline', href: '/timetableTab' },
    { key: 'calendar', label: '캘린더', icon: 'today-outline', href: '/calendar' },
    { key: 'menu', label: '전체', icon: 'grid-outline', href: '/profile' }
] as const;

export type HomeTab = typeof HOME_TABS[number]['key'];

export const HOME_TAB_ROUTES = HOME_TABS.map(({ href }) => href);

// Route and native tab names share the same source, so a path change also updates both navigation paths.
export const HOME_TABS_BY_PATH = new Map<string, HomeTab>(HOME_TABS.map(({ href, key }) => [href, key]));
