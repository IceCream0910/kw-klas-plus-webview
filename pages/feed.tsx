import styles from '../components/feed/FeedPage.module.css';
import type { Advisor, CafeteriaData, SchoolNotice } from '../lib/feedTypes';
import type { AcademicProfile } from '../lib/profile/types';

declare global {
  interface Window {
    receiveDeadlineData?: (json: string) => void;
    receiveNoticeData?: (json: string) => void;
    openBuildingMap?: (name: string) => void;
  }
}

import { hasKlasSession } from '../lib/core/nativeApp';
import { setSearchSession } from '../lib/search/session';
import KlasNativeBridge from '../lib/core/klasNativeBridge';
import React, { useState, useEffect, useRef } from 'react';
import { useRouter } from 'next/router';
import TodaysCafeteriaMenu from '../components/feed/TodaysCafeteria';
import IonIcon from '@reacticons/ionicons';
import { getStoredData, setStoredData } from '../lib/core/storageUtils';
import LectureNotices from '../components/lecture/lectureNotices';
import Spacer from '../components/common/spacer';
import toast, { Toaster } from 'react-hot-toast';
import { KLAS } from '../lib/core/klas';
import Header from '../components/common/header';
import { useTimetableStatus } from '../lib/timetable/useTimetableStatus';
import { useDeadlines } from '../lib/calendar/useDeadlines';
import { initializePullToRefresh } from '../lib/pullToRefreshUtils';
import Card from '../components/common/Card';
import CurrentStatus from '../components/feed/CurrentStatus';
import FeedDeadlines from '../components/feed/FeedDeadlines';
import { Skeleton, SkeletonBox, SkulletProvider } from 'skullet/react';
import { SkeletonLayouts } from '../components/common/Skeleton';
import NoticeTabs from '../components/feed/NoticeTabs';
import NoticeList, { isValidNoticeRow } from '../components/feed/NoticeList';
import AdvisorInfo from '../components/feed/AdvisorInfo';
import CampusMapSheet from '../components/common/CampusMapSheet';
import Logo from '../components/common/Logo';
import { identifyUser } from '../lib/core/analytics';
import { scheduleHomeTabPrefetch } from '../lib/core/homeTabPrefetch';

const SEMESTER_SCHEDULE = [
  { yearHakgi: '2026,3', start: new Date(2026, 5, 23), end: new Date(2026, 6, 13) },
  { yearHakgi: '2026,2', start: new Date(2026, 8, 1), end: new Date(2026, 11, 21) },
  { yearHakgi: '2026,4', start: new Date(2026, 11, 22), end: new Date(2027, 0, 14) },
  { yearHakgi: '2027,1', start: new Date(2027, 2, 2), end: new Date(2027, 5, 21) },
  { yearHakgi: '2027,3', start: new Date(2027, 5, 22), end: new Date(2027, 6, 12) },
  { yearHakgi: '2027,2', start: new Date(2027, 8, 1), end: new Date(2027, 11, 21) },
  { yearHakgi: '2027,4', start: new Date(2027, 11, 22), end: new Date(2028, 0, 11) }
];

const statusPlaceholder = (
  <div className="feed-status-sample">
    <SkeletonBox width="32%" height={18} />
    <SkeletonBox width="64%" height={18} />
    <SkeletonBox width="38%" height={14} />
    <SkeletonBox width={152} height={36} radius="12px" />
  </div>
);

const NO_COURSE_STATUS_TEXT = '지금은 선택된<br/>학기 중이 아니에요.';
const NO_SEMESTER_STATUS_TEXT = '현재 진행중인<br/>학기가 없어요.';

const getCurrentSemesterYearHakgi = (today = new Date()) => {
  const currentDate = new Date(today.getFullYear(), today.getMonth(), today.getDate());
  const matched = SEMESTER_SCHEDULE.find(({ start, end }) => currentDate >= start && currentDate <= end);
  return matched ? matched.yearHakgi : null;
};

function isValidCafeteriaData(input: unknown): input is CafeteriaData {
  const data = input as CafeteriaData | null | undefined;
  return !!data && typeof data === 'object' && Array.isArray(data.restaurants) &&
    data.restaurants.every(restaurant => (
      restaurant && typeof restaurant === 'object' && Array.isArray(restaurant.weeklyMenu) &&
      restaurant.weeklyMenu.every(entry => (
        entry && typeof entry === 'object' &&
        [entry.date, entry.day, entry.menu].every(value => value == null || typeof value === 'string')
      ))
    ));
}

export default function Feed() {
  const router = useRouter();
  const [yearHakgi] = useState(() => {
    if (typeof window === 'undefined') return null;
    const urlParams = new URLSearchParams(window.location.search);
    return urlParams.get('yearHakgi') || localStorage.getItem('currentYearHakgi');
  });
  const [token, setToken] = useState<string | null>(null);
  const [cafeteria, setCafeteria] = useState<CafeteriaData | null>(null);
  const [cafeteriaLoading, setCafeteriaLoading] = useState(true);
  const [cafeteriaError, setCafeteriaError] = useState(false);
  const [kwNotice, setKWNotice] = useState<SchoolNotice[] | null>(null);
  const [kwNoticeLoading, setKwNoticeLoading] = useState(true);
  const [kwNoticeError, setKwNoticeError] = useState(false);
  const noticeRequestIdRef = useRef(0);
  const [advisor, setAdvisor] = useState<Advisor | null>(null);
  const [kwNoticeTab, setKwNoticeTab] = useState("");
  const [mapSheetOpen, setMapSheetOpen] = useState(false);
  const [selectedBuilding, setSelectedBuilding] = useState<string | null>(null);
  const feedInitialContentReady = !cafeteriaLoading && !kwNoticeLoading;

  const {
    statusText,
    selectedSubj,
    selectedSubjName,
    showClassActions,
    setTimetableData
  } = useTimetableStatus();

  const {
    filteredDeadlines,
    excludeNotStarted,
    showToggle,
    processAndSetDeadlines,
    handleToggleChange
  } = useDeadlines();

  const currentSemesterYearHakgi = getCurrentSemesterYearHakgi();
  const isSemesterMismatch = Boolean(currentSemesterYearHakgi && yearHakgi && currentSemesterYearHakgi !== yearHakgi);
  const isNoSemester = !currentSemesterYearHakgi;

  let displayedStatusText;
  if (isNoSemester) {
    displayedStatusText = NO_SEMESTER_STATUS_TEXT;
  } else if (isSemesterMismatch) {
    displayedStatusText = NO_COURSE_STATUS_TEXT;
  } else {
    displayedStatusText = statusText;
  }

  const canShowClassActions = (isSemesterMismatch || isNoSemester) ? false : showClassActions;
  const displayedSelectedSubj = (isSemesterMismatch || isNoSemester) ? null : selectedSubj;
  const displayedSelectedSubjName = (isSemesterMismatch || isNoSemester) ? null : selectedSubjName;
  const isNoCourseStatus = (isSemesterMismatch || isNoSemester);

  useEffect(() => {
    setupWindowFunctions();
    try { KlasNativeBridge.completePageLoad() } catch (error) { console.log('not app') }

    // 더미데이터
    if (process.env.NEXT_PUBLIC_DEVELOPMENT == 'true') {
      const dummyDeadlines = [
        {
          name: '광운인되기',
          subj: 'CS101',
          onlineLecture: [{ hourGap: 10, startDate: '2026-06-05' }],
          task: [],
          teamTask: []
        },
        {
          name: '광운인졸업하기',
          subj: 'MA102',
          onlineLecture: [{ hourGap: 152, startDate: null }],
          task: [{ hourGap: 60, startDate: null }],
          teamTask: [{ hourGap: 0, startDate: null }]
        }
      ];
      window.receiveDeadlineData!(JSON.stringify(dummyDeadlines));

      const dummyTimetable = {
        0: [
          { day: 0, title: '알고리즘', subj: 'CS101', startTime: '00:00', endTime: '24:00', info: 'Prof. X' }
        ],
        1: [{ day: 1, title: '알고리즘', subj: 'CS101', startTime: '00:00', endTime: '24:00', info: 'Prof. X' }], 2: [{ day: 2, title: '알고리즘', subj: 'CS101', startTime: '12:00', endTime: '24:00', info: '비401/김광운' }], 3: [{ day: 3, title: '알고리즘', subj: 'CS101', startTime: '00:00', endTime: '24:00', info: '비401/김광운' }], 4: [{ day: 4, title: '알고리즘', subj: 'CS101', startTime: '00:00', endTime: '24:00', info: 'Prof. X' }], 5: [{ day: 5, title: '알고리즘', subj: 'CS101', startTime: '00:00', endTime: '24:00', info: 'Prof. X' }], 6: [{ day: 6, title: '알고리즘', subj: 'CS101', startTime: '00:00', endTime: '24:00', info: 'Prof. X' }]
      };
      window.receiveTimetableData!(JSON.stringify(dummyTimetable));
    }

    const pullToRefresh = initializePullToRefresh();

    return () => {
      pullToRefresh.destroy();
      delete window.receiveDeadlineData;
      delete window.receiveNoticeData;
      delete window.receiveTimetableData;
      delete window.openBuildingMap;
    }
  }, []);

  useEffect(() => {
    if (!hasKlasSession(token)) return;
    KLAS<{ rspnsblProfsr: Advisor | null }>("https://klas.kw.ac.kr/std/cmn/frame/StdHome.do", token, { searchYearhakgi: yearHakgi })
      .then((data) => {
        setAdvisor(data.rspnsblProfsr);
      })
      .catch((error) => {
        console.error('Error fetching advisor:', error);
      });
  }, [token, yearHakgi]);

  const setupWindowFunctions = () => {
    window.receiveDeadlineData = (json) => {
      processAndSetDeadlines(JSON.parse(json));
    };

    window.receiveTimetableData = (json) => {
      setTimetableData(JSON.parse(json));
    };

    window.openBuildingMap = (buildingName) => {
      if (!buildingName) return;
      setSelectedBuilding(buildingName);
      setMapSheetOpen(true);
    }

    window.receiveToken = (receivedToken) => {
      if (hasKlasSession(receivedToken)) {
        setSearchSession(receivedToken);
        if (receivedToken) setToken(receivedToken);
        KLAS<AcademicProfile>("https://klas.kw.ac.kr/std/cps/inqire/AtnlcScreHakjukInfo.do", receivedToken)
          .then((data) => {
            if (data && data.hakbun) {
              localStorage.setItem('klasplus_lastSessionID', data.hakbun);
              identifyUser(data.hakbun);
            }
          })
          .catch((error) => {
            console.error('Error fetching hakbun:', error);
          });
      }
    };
  };

  useEffect(() => {
    const cachedData = getStoredData<{ data: CafeteriaData; expiresAt: number }>('cafeteriaData');
    if (cachedData && Date.now() < cachedData.expiresAt && isValidCafeteriaData(cachedData.data)) {
      setCafeteria(cachedData.data);
      setCafeteriaError(false);
      setCafeteriaLoading(false);
      return;
    }

    const controller = new AbortController();
    const loadCafeteria = async () => {
      try {
        const response = await fetch('/api/crawler/cafeteria', { signal: controller.signal });
        if (!response.ok) throw new Error(`Cafeteria request failed (${response.status})`);
        const data = await response.json();
        if (!isValidCafeteriaData(data)) throw new Error('Invalid cafeteria data');
        if (controller.signal.aborted) return;

        const now = new Date();
        const sunday = new Date(now);
        sunday.setDate(now.getDate() + (7 - now.getDay()));
        sunday.setHours(23, 59, 59, 999);
        setStoredData('cafeteriaData', { data, expiresAt: sunday.getTime() });
        setCafeteria(data);
        setCafeteriaError(false);
        setCafeteriaLoading(false);
      } catch (error) {
        if (controller.signal.aborted) return;
        console.error('Error fetching cafeteria:', error);
        setCafeteriaError(true);
        setCafeteriaLoading(false);
      }
    };
    loadCafeteria();
    return () => controller.abort();
  }, []);

  useEffect(() => {
    if (kwNoticeTab == null) return;

    const requestId = ++noticeRequestIdRef.current;
    const controller = new AbortController();
    setKWNotice(null);
    setKwNoticeError(false);
    setKwNoticeLoading(true);

    const loadNotices = async () => {
      try {
        const response = await fetch('/api/crawler/kwNotice?srCategoryId=' + encodeURIComponent(kwNoticeTab), { signal: controller.signal });
        if (!response.ok) throw new Error(`School notice request failed (${response.status})`);
        const data = await response.json();
        if (!Array.isArray(data)) throw new Error('Invalid school notice data');
        if (controller.signal.aborted || requestId !== noticeRequestIdRef.current) return;

        setKWNotice(data.filter(isValidNoticeRow));
        setKwNoticeError(false);
        setKwNoticeLoading(false);
      } catch (error) {
        if (controller.signal.aborted || requestId !== noticeRequestIdRef.current) return;
        console.error('Error fetching school notices:', error);
        setKWNotice([]);
        setKwNoticeError(true);
        setKwNoticeLoading(false);
      }
    };
    loadNotices();

    return () => {
      noticeRequestIdRef.current += 1;
      controller.abort();
    };
  }, [kwNoticeTab]);

  useEffect(() => {
    if (!feedInitialContentReady) return;
    return scheduleHomeTabPrefetch({ router, currentPath: router.pathname });
  }, [feedInitialContentReady, router]);

  return (
    <>
      <div className={`feed-page ${styles.page}`}>
        <Toaster position="top-center" />
        <Header title={<Logo size={40} />} />
        <div className='pull-to-swipe-area'>
          <SkulletProvider reveal="together">
            <Skeleton
              loading={!displayedStatusText}
              skeleton={statusPlaceholder}
              label="수업 상태 불러오는 중"
           >
              {displayedStatusText && (
                <CurrentStatus
                  statusText={displayedStatusText}
                  showClassActions={canShowClassActions}
                  isNoCourse={isNoCourseStatus}
                  selectedSubj={displayedSelectedSubj}
                  selectedSubjName={displayedSelectedSubjName}
               />
              )}
            </Skeleton>

            <Spacer y={25} />
            <FeedDeadlines
              items={filteredDeadlines}
              showToggle={showToggle}
              excludeNotStarted={excludeNotStarted}
              onToggle={handleToggleChange}
              yearHakgi={yearHakgi}
           />
          </SkulletProvider>

          <Spacer y={20} />
          <div className="feed-bottom-layout">
            <div className="area-lecture">
              <LectureNotices token={token} />
            </div>

            <div className="area-cafeteria">
              <Card
                title={
                  <span
                    className={styles.cardTitle}
                    onClick={() => KlasNativeBridge.openPage('https://www.kw.ac.kr/ko/life/facility11.jsp')}
                 >
                    학식 <IonIcon name="chevron-forward" />
                  </span>}
                isAnimated={false}
                className={styles.cafeteriaCard}
             >
                {cafeteriaLoading ? (
                  <SkeletonLayouts.CafeteriaInfo />
                ) : cafeteriaError ? (
                  <p className={styles.errorNote}>학식 정보를 불러오지 못했어요.</p>
                ) : (
                  <TodaysCafeteriaMenu data={cafeteria} />
                )}
              </Card>
            </div>

            <div className="area-notices">
              <Card
                isAnimated={false}
                className={styles.noticesCard}
                title={
                  <span
                    className={styles.cardTitle}
                    onClick={() => KlasNativeBridge.openPage('https://www.kw.ac.kr/ko/life/notice.jsp?srCategoryId=&mode=list&searchKey=1&searchVal=')}
                 >
                    학교 공지사항 <IonIcon name="chevron-forward" />
                  </span>
                }
             >
                <NoticeTabs
                  activeTab={kwNoticeTab}
                  onTabChange={setKwNoticeTab}
               />
                <NoticeList
                  notices={kwNotice}
                  isLoading={kwNoticeLoading}
                  error={kwNoticeError}
               />
              </Card>
            </div>

            <div className="area-advisor">
              <AdvisorInfo
                advisor={advisor}
                isLoading={Boolean(!advisor && token)}
             />
            </div>
          </div>

          <br /> <br />
          <br />
          <Spacer y={30} />
        </div>
      </div>
      <CampusMapSheet
        open={mapSheetOpen}
        buildingName={selectedBuilding}
        onClose={() => setMapSheetOpen(false)}
     />
    </>
  );
}
