import KlasNativeBridge from '../../lib/core/klasNativeBridge';
import { isNativeFeatureCompatible } from '../../lib/core/nativeApp';
import { useSyncExternalStore } from "react";
import IonIcon from "@reacticons/ionicons";
import { useRouter } from "next/router";
import GradualBlur from "../common/GradualBlur";
import { HOME_TABS, type HomeTab } from "../../lib/core/homeTabs";

const emptySubscribe = () => () => { };

const getClientCompat = () => isNativeFeatureCompatible("bottomNav");
const getNativeBottomNavCompat = () => isNativeFeatureCompatible("nativeBottomNav");
const getSystemTabBarCompat = () => isNativeFeatureCompatible("systemTabBar");

const getServerCompat = () => false;

function BottomNav({ currentTab }: { currentTab: HomeTab }) {
    const isCompatible = useSyncExternalStore(emptySubscribe, getClientCompat, getServerCompat);
    const hasNativeBottomNav = useSyncExternalStore(emptySubscribe, getNativeBottomNavCompat, getServerCompat);
    const hasSystemTabBar = useSyncExternalStore(emptySubscribe, getSystemTabBarCompat, getServerCompat);
    const router = useRouter();

    const handleTabClick = (tab: typeof HOME_TABS[number]) => {
        if (tab) {
            router.push(tab.href);
            try {
                KlasNativeBridge.performHapticFeedback("CLOCK_TICK");
            } catch (error) { }
        }
    };

    if (!isCompatible) {
        return null;
    }

    return (
        <>
            <nav className="app-bottom-nav">
                {!hasNativeBottomNav && <div className="app-bottom-nav-inner">
                    {HOME_TABS.map((tab) => {
                        const isActive = tab.key === currentTab;
                        return (
                            <button
                                key={tab.key}
                                type="button"
                                className={`bottom-nav-tab-button app-nav-tab`}
                                onClick={() => handleTabClick(tab)}
                                aria-label={tab.label}
                                aria-current={isActive ? 'page' : undefined}
                            >
                                <IonIcon
                                    name={tab.icon}
                                    className="app-nav-icon"
                                />
                                <span className="app-nav-label">
                                    {tab.label}
                                </span>
                            </button>
                        );
                    })}
                </div>}

                {!hasSystemTabBar && <GradualBlur
                    position="bottom"
                    height="8rem"
                    strength={1.5}
                />}
            </nav>
        </>
    );
}

export default BottomNav;
