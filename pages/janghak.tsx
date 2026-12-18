import RollingNumber from '../components/common/RollingNumber';
import AcademicLoading from '../components/academic/AcademicLoading';
import ui from '../components/academic/Academic.module.css';
import IonIcon from '@reacticons/ionicons';
import styles from '../components/academic/scholarship/Scholarship.module.css';
import FloatingBackHeading from '../components/common/FloatingBackHeading';
import { hasKlasSession } from '../lib/core/nativeApp';
import KlasNativeBridge from '../lib/core/klasNativeBridge';
import React, { useState, useEffect } from 'react';
import { KLAS } from '../lib/core/klas';

interface ScholarshipHistory {
  janghakName: string;
  yearHakgi?: string;
  janghakAmt?: string | number;
}

function amount(rows: ScholarshipHistory[]) {
  const values = rows.map((row) =>
    String(row.janghakAmt ?? '')
      .replaceAll(',', '')
      .trim(),
  );
  if (values.some((v) => !v || !Number.isFinite(Number(v)))) return '금액 미상';
  return values.reduce((sum, v) => sum + Number(v), 0).toLocaleString('ko-KR') + '원';
}

export default function Janghak() {
  const [token, setToken] = useState('');
  const [janghak, setJanghak] = useState<ScholarshipHistory[]>([]);
  const [isLoading, setIsLoading] = useState(true);

  const [failed, setFailed] = useState(false);
  const [revision, reload] = useState(0);
  const [closed, setClosed] = useState<string[]>([]);
  const groups = new Map<string, ScholarshipHistory[]>();
  for (const row of janghak) {
    const key = row.yearHakgi || '';
    if (!groups.has(key)) groups.set(key, []);
    groups.get(key)!.push(row);
  }
  const keys = [...groups.keys()].sort((a, b) => b.localeCompare(a, 'ko', { numeric: true }));
  const retry = () => reload((n) => n + 1);

  useEffect(() => {
    window.receiveToken = (receivedToken) => {
      if (hasKlasSession(receivedToken)) if (receivedToken) setToken(receivedToken);
    };
    return () => {
      window.receiveToken = undefined;
    };
  }, []);

  useEffect(() => {
    if (!hasKlasSession(token)) return;

    const controller = new AbortController();
    setFailed(false);
    setIsLoading(true);
    KLAS<ScholarshipHistory[]>(
      'https://klas.kw.ac.kr/std/cps/inqire/JanghakHistoryStdList.do',
      token,
      undefined,
      { signal: controller.signal },
    )
      .then((data) => {
        if (controller.signal.aborted) return;
        if (!Array.isArray(data)) throw new Error('Invalid scholarship history');
        setJanghak(data);
        setClosed([]);
        setIsLoading(false);
      })
      .catch(() => {
        if (controller.signal.aborted) return;
        setFailed(true);
        setIsLoading(false);
      });
    return () => controller.abort();
  }, [token, revision]);

  const handleOpenScholarshipInfo = () => {
    KlasNativeBridge.openPage('https://www.kw.ac.kr/ko/life/summary.jsp');
  };

  return (
    <main className={`janghak-page ${ui.page}`}>
      <FloatingBackHeading className="page-heading floating-back-heading--top-margin">
        장학 조회
      </FloatingBackHeading>
      <AcademicLoading page="장학" loading={isLoading}>
        {failed ? (
          <button onClick={retry}>장학 내역을 불러오지 못했어요. 다시 시도</button>
        ) : janghak.length <= 0 ? (
          <>
            <div className={`tw:left-[0] tw:right-[0] tw:top-[50%] ${styles.empty}`}>
              <h3 className="tw:text-center">
                지금까지 수여받은
                <br />
                장학금이 아직 없어요!
              </h3>
              <button onClick={handleOpenScholarshipInfo} className={styles.guide}>
                학부 장학안내 보러가기
              </button>
            </div>
          </>
        ) : (
          <div className="rr-mask">
            <section>
              <div className={ui.label}>총 장학 금액</div>
              <div className={`${ui.hero} ${ui.amount}`}>
                <RollingNumber value={amount(janghak)} />
              </div>
              <div className={ui.meta}>
                <span>
                  {keys.length}개 학기 · 총 {janghak.length}건
                </span>
                <button className={ui.action} onClick={() => setClosed(closed.length ? [] : keys)}>
                  <IonIcon name={closed.length ? 'expand-outline' : 'contract-outline'} />
                  {closed.length ? '모두 펼치기' : '모두 접기'}
                </button>
              </div>
            </section>
            {keys.map((key) => {
              const rows = groups.get(key)!;
              const open = !closed.includes(key);
              return (
                <section className={ui.term} key={key}>
                  <button
                    className={ui.row}
                    aria-expanded={open}
                    onClick={() => setClosed(open ? [...closed, key] : closed.filter((k) => k !== key))}
                  >
                    <span>
                      {key.replace(/^(\d{4})-(\d+)$/, '$1학년도 $2학기') || '학기 미상'}{' '}
                      <small style={{ display: 'inline' }}>{rows.length}건</small>
                    </span>
                    <strong>{amount(rows)}</strong>
                    <i />
                  </button>
                  {open &&
                    rows.map((row, index) => (
                      <div key={index} className={`${ui.row} ${ui.detail}`}>
                        <span>{row.janghakName}</span>
                        <b>{amount([row])}</b>
                      </div>
                    ))}
                </section>
              );
            })}
          </div>
        )}
      </AcademicLoading>
    </main>
  );
}
