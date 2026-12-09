import DemoSettingsModal from '../components/DemoSettingsModal';
import { cancelNativeKlasRequests } from '../lib/klas/nativeTransport';
import KlasNativeBridge from '../lib/core/klasNativeBridge';
import "../styles/globals.css";
import { useCallback, useEffect, useState } from "react";
import Script from 'next/script';
import { useRouter } from 'next/router';
import { ANALYTICS_ENABLED, identifyUser } from '../lib/core/analytics';
import Head from 'next/head';
import SearchProvider from '../components/search/SearchProvider';
import NativeAccessGate from '../components/common/NativeAccessGate';
import { isNativeFeatureCompatible } from '../lib/core/nativeApp';
import { installFloatingBack, resetFloatingBack } from '../lib/core/floatingBack';
import HomeTabTransition from '../components/common/HomeTabTransition';

const READING_ROUTES = new Set([
  '/boardView',
  '/lecturePlan',
  '/privacy',
  '/tos'
]);

const BALANCED_ROUTES = new Set([
  '/boardList',
  '/grade',
  '/janghak',
  '/lectureHome',
  '/onlineLecture',
  '/ranking',
  '/searchLecturePlan',
  '/settings'
]);

if (typeof window !== 'undefined') installFloatingBack(window);

const HOME_TAB_PATHS = {
  feed: '/feed',
  timetable: '/timetableTab',
  calendar: '/calendar',
  menu: '/profile'
};

const HOME_TABS_BY_PATH = Object.fromEntries(
  Object.entries(HOME_TAB_PATHS).map(([tab, path]) => [path, tab])
);
const HOME_TAB_ROUTES = Object.values(HOME_TAB_PATHS);

const getShellClassName = (pathname) => {
  if (pathname.startsWith('/modal/')) return 'app-shell app-shell--modal';
  if (['/', '/download', '/changelog'].includes(pathname)) return 'app-shell app-shell--flush';
  if (pathname === '/agent') return 'app-shell app-shell--legacy-edge app-shell--agent';
  if (pathname === '/onboarding') return 'app-shell app-shell--legacy-edge';
  if (READING_ROUTES.has(pathname)) return 'app-shell app-shell--reading';
  if (BALANCED_ROUTES.has(pathname)) return 'app-shell app-shell--balanced';
  return 'app-shell';
};

function MyApp({ Component, pageProps }) {
  const router = useRouter();
  const homeTab = HOME_TABS_BY_PATH[router.pathname];
  const [nativeReady, setNativeReady] = useState(false);
  const handleNativeReady = useCallback(() => setNativeReady(true), []);
  useEffect(() => {
    router.events.on('routeChangeComplete', resetFloatingBack);
    router.events.on('routeChangeStart', cancelNativeKlasRequests);
    window.addEventListener('pagehide', cancelNativeKlasRequests);
    window.addEventListener('klas-search-reset', cancelNativeKlasRequests);
    return () => {
      router.events.off('routeChangeComplete', resetFloatingBack);
      router.events.off('routeChangeStart', cancelNativeKlasRequests);
      window.removeEventListener('pagehide', cancelNativeKlasRequests);
      window.removeEventListener('klas-search-reset', cancelNativeKlasRequests);
      cancelNativeKlasRequests();
    };
  }, [router.events]);


  useEffect(() => {
    if (!nativeReady || !KlasNativeBridge.isAvailable()) return;
    const navigateFromNative = (tab) => {
      if (!Object.prototype.hasOwnProperty.call(HOME_TAB_PATHS, tab)) return false;
      router.push(HOME_TAB_PATHS[tab]).catch((error) => {
        console.error('Failed to navigate to the native tab:', error);
      });
      return true;
    };

    window.klasNativeNavigate = navigateFromNative;

    if (!process.env.NEXT_PUBLIC_DEVELOPMENT && 'serviceWorker' in navigator) {
      navigator.serviceWorker.register('/sw.js')
        .then(registration => {
          console.log('Service Worker registered successfully:', registration.scope);
        })
        .catch(error => {
          console.log('Service Worker registration failed:', error);
        });
    }

    const path = window.location.pathname.replace(/\/$/, '');
    if (path !== '/boardList' && path !== '/boardView') {
      try {
        Promise.resolve(KlasNativeBridge.completePageLoad()).catch((error) => {
          console.error('Failed to complete native page load:', error);
        });
      } catch (error) {
        console.error('Failed to complete native page load:', error);
      }
    }

    const handleRouteChange = (url = router.asPath) => {
      const hakbun = localStorage.getItem('klasplus_lastSessionID');
      if (hakbun) {
        identifyUser(hakbun);
      }

      const path = url.split(/[?#]/, 1)[0];
      const tab = HOME_TABS_BY_PATH[path];
      if (tab && isNativeFeatureCompatible('nativeBottomNav') && KlasNativeBridge.isAvailable('changeTab')) {
        try {
          Promise.resolve(KlasNativeBridge.changeTab(tab)).catch((error) => {
            console.error('Failed to sync the native tab:', error);
          });
        } catch (error) {
          console.error('Failed to sync the native tab:', error);
        }
      }
    };

    setTimeout(handleRouteChange, 1000);
    router.events.on('routeChangeComplete', handleRouteChange);

    return () => {
      router.events.off('routeChangeComplete', handleRouteChange);
      if (window.klasNativeNavigate === navigateFromNative) {
        delete window.klasNativeNavigate;
      }
    };
  }, [nativeReady, router.events]);

  return (
    <>
      <Head>
        <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover" />
      </Head>
      <NativeAccessGate onNativeReady={handleNativeReady}><SearchProvider><div className={`${getShellClassName(router.pathname)}${homeTab ? ' app-shell--with-bottom-nav' : ''}`}>
        {homeTab ? (
          <HomeTabTransition pathname={router.pathname} paths={HOME_TAB_ROUTES} currentTab={homeTab}>
            <Component {...pageProps} />
          </HomeTabTransition>
        ) : <Component {...pageProps} />}
        <DemoSettingsModal />
      </div></SearchProvider></NativeAccessGate>
      {ANALYTICS_ENABLED && <Script
        src="https://rybbit.yuntae.in/api/script.js"
        data-site-id="e4129eea280e"
        data-replay-mask-text-selectors='[".rr-mask"]'
        strategy="afterInteractive"
      />}
      <Script src="https://embed.released.so/1/embed.js" />
    </>
  );
}

export default MyApp;
