export const TIME_CONSTANTS = {
    MINUTE_TO_MS: 60000,
    HOUR_TO_MS: 3600000,
    DAY_TO_MS: 86400000,
    UPDATE_INTERVAL: 60000,
};

export const DEADLINE_COLORS = {
    URGENT: 'var(--red)',
    WARNING: 'var(--orange)',
    SAFE: 'var(--green)',
};

export const DEADLINE_THRESHOLDS = {
    URGENT: 24,
    WARNING: 96,
};

export const BUILDING_MAP_URLS = {
    '누리': 'https://naver.me/G65JGSGc',
    '문화': 'https://naver.me/FK5vCrqC',
    '한울': 'https://naver.me/5tJtisN6',
    '연구': 'https://naver.me/5eZJ0BvX',
    '옥의': 'https://naver.me/565F45w6',
    '비마': 'https://naver.me/xBwfkQLH',
    '참빛': 'https://naver.me/Gal5ZmBK',
    '새빛': 'https://naver.me/Gq8SGz6z',
    '화도': 'https://naver.me/5uIEX9an',
    '기념': 'https://naver.me/58NfGdrj'
};

export const WEEKEND_DAYS = [5, 6];

export const KW_NOTICE_CATEGORIES = {
    ALL: "",
    ACADEMIC: "1"
};

interface PullToRefreshConfig {
    distThreshold: number;
    distMax: number;
    distReload: number;
    instructionsPullToRefresh: string;
    instructionsReleaseToRefresh: string;
    instructionsRefreshing: string;
    shouldPullToRefresh?: () => boolean;
}
export const PULL_TO_REFRESH_CONFIG: PullToRefreshConfig = {
    distThreshold: 70,
    distMax: 80,
    distReload: 70,
    instructionsPullToRefresh: ' ',
    instructionsReleaseToRefresh: '새로고침하려면 놓기',
    instructionsRefreshing: '새로운 정보를 불러오는 중'
};

export const UI_CONSTANTS = {
    SKELETON_HEIGHT: {
        SMALL: '20px',
        MEDIUM: '60px',
        LARGE: '80px',
        EXTRA_LARGE: '150px'
    },
    CARD_BORDER_RADIUS: '15px',
    BUTTON_PADDING: '10px 15px'
};
