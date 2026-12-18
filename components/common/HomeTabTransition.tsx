import type { ReactNode } from 'react';
import type { HomeTab } from '../../lib/core/homeTabs';
import { Ssgoi, spring } from '@ssgoi/react';
import { slide } from '@ssgoi/react/view-transitions';
import { useMemo, useState, useSyncExternalStore } from 'react';
import BottomNav from './bottomNav';
import HomeTabHeaderContext from './HomeTabHeaderContext';
import { HeaderBar } from './header';

const REDUCED_MOTION = '(prefers-reduced-motion: reduce)';
const CALENDAR_PATH = '/calendar';
const slideSpring = spring({ stiffness: 470, damping: 43, restDelta: 0.005, restSpeed: 0.05 });
type SlideOverride = NonNullable<NonNullable<Parameters<typeof slide>[1]>['override']>['forward'];
const setSlideSpring: NonNullable<SlideOverride> = ({ animation }) => animation.set({ integrator: slideSpring });
const homeTabSlide = slide({}, { override: { forward: setSlideSpring, backward: setSlideSpring } });

function subscribeToMotionPreference(onChange: () => void) {
    const query = window.matchMedia(REDUCED_MOTION);
    query.addEventListener('change', onChange);
    return () => query.removeEventListener('change', onChange);
}

function shouldReduceMotion() {
    return window.matchMedia(REDUCED_MOTION).matches || typeof Element.prototype.animate !== 'function';
}

interface HomeTabTransitionProps {
    pathname: string;
    paths: string[];
    currentTab: HomeTab;
    children: ReactNode;
}

export default function HomeTabTransition({ pathname, paths, currentTab, children }: HomeTabTransitionProps) {
    const [calendarHost, setCalendarHost] = useState<HTMLDivElement | null>(null);
    const [titleHost, setTitleHost] = useState<HTMLDivElement | null>(null);
    const header = useMemo(() => ({ calendarHost, titleHost }), [calendarHost, titleHost]);
    const reducedMotion = useSyncExternalStore(subscribeToMotionPreference, shouldReduceMotion, () => true);
    const config = useMemo(() => ({
        scrollLock: false,
        transitions: reducedMotion ? [] : [{ ordered: paths, transition: homeTabSlide }]
    }), [paths, reducedMotion]);

    return (
        <div className="home-tab-transition">
            <HomeTabHeaderContext.Provider value={header}>
                <div className="home-tab-pages">
                    <Ssgoi config={config}>
                        <div key={pathname} className="home-tab-page" data-ssgoi-transition={pathname}>
                            <div className="home-tab-content">{children}</div>
                        </div>
                    </Ssgoi>
                </div>
            </HomeTabHeaderContext.Provider>
            <HeaderBar titleRef={setTitleHost} inactive={pathname === CALENDAR_PATH} />
            <div ref={setCalendarHost} className="home-tab-header" />
            <BottomNav currentTab={currentTab} />
        </div>
    );
}
