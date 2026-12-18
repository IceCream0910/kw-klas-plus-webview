import RollingNumber from '../components/common/RollingNumber';
import AcademicLoading from '../components/academic/AcademicLoading';
import Card from '../components/common/Card';
import styles from '../components/academic/Academic.module.css';
import FloatingBackHeading from '../components/common/FloatingBackHeading';
import { hasKlasSession } from '../lib/core/nativeApp';

import { useState, useEffect, useMemo, useRef } from 'react';
import { Line } from 'react-chartjs-2';
import {
  Chart as ChartJS,
  CategoryScale,
  LinearScale,
  PointElement,
  LineElement,
  Filler,
  Title,
  Tooltip,
  Legend,
} from 'chart.js';
import handleCalculateGPA, {
  calculateGPA,
  type KlasSemesterGrades,
  type Semester,
} from '../lib/grade/calculateGPA';
import IonIcon from '@reacticons/ionicons';

import { KLAS } from '../lib/core/klas';

import { type GradeTotals } from '../lib/grade/gradeUtils';
ChartJS.register(CategoryScale, LinearScale, PointElement, LineElement, Filler, Title, Tooltip, Legend);

export default function Grade() {
  const [token, setToken] = useState('');
  const [terms, setTerms] = useState<Semester[]>();
  const [totals, setTotals] = useState<GradeTotals>();
  const [revision, reload] = useState(0);
  const [failed, setFailed] = useState(false);
  const [metric, setMetric] = useState<'averageGPA' | 'majorGPA' | 'nonMajorGPA'>('averageGPA');
  const [byType, setByType] = useState(false);
  const [expanded, expand] = useState('');
  const [exclude, setExclude] = useState(false);
  const [dark, setDark] = useState(false);
  const basis = exclude ? 'excludeF' : 'includeF';

  useEffect(() => {
    window.receiveToken = (value) => {
      if (value) setToken(value);
    };
    const media = window.matchMedia('(prefers-color-scheme: dark)');
    const update = () => setDark(media.matches);
    update();
    media.addEventListener('change', update);
    return () => {
      media.removeEventListener('change', update);
      window.receiveToken = undefined;
    };
  }, []);

  useEffect(() => {
    if (!hasKlasSession(token)) return;
    const controller = new AbortController();
    const { signal } = controller;
    setFailed(false);
    Promise.all([
      KLAS<KlasSemesterGrades[]>(
        'https://klas.kw.ac.kr/std/cps/inqire/AtnlcScreSungjukInfo.do',
        token,
        undefined,
        { signal },
      ),
      KLAS<GradeTotals>('https://klas.kw.ac.kr/std/cps/inqire/AtnlcScreSungjukTot.do', token, undefined, {
        signal,
      }),
    ])
      .then(([data, summary]) => {
        if (signal.aborted) return;
        setTerms(handleCalculateGPA(data));
        setTotals(summary);
      })
      .catch(() => {
        if (!signal.aborted) setFailed(true);
      });
    return () => controller.abort();
  }, [token, revision]);

  const grades = useMemo(() => calculateGPA(terms ?? []), [terms]);
  const semesters = grades.slice(0, -1);
  const chart = semesters.filter((_, i) => terms![i].semester <= 2);
  const categories = useMemo(() => {
    const codes = new Set(terms?.flatMap((t) => t.lectures.map((l) => l.classification)));
    return Array.from(codes, (code) => {
      const filtered = terms!.map((t) => ({
        ...t,
        lectures: t.lectures.filter((l) => l.classification === code),
        subjects: t.subjects.filter((_, i) => t.lectures[i].classification === code),
      }));
      const scores = calculateGPA(filtered);
      return {
        ...scores[scores.length - 1],
        name: code || '기타',
        subjects: filtered.flatMap((t) => t.subjects).reverse(),
      };
    });
  }, [terms]);
  const modes = { averageGPA: '전체', majorGPA: '전공', nonMajorGPA: '전공 외' } as const;
  const color = dark ? '#ffaaa4' : '#c70000';
  const ticks = { color: dark ? '#e2dada' : '#766b6b', maxRotation: 0, font: { size: 12 } };
  const scroll = useRef<HTMLDivElement>(null);
  const hasScores = chart.some((t) => t[metric][basis] !== '-');
  useEffect(() => {
    const el = scroll.current;
    if (!el || !hasScores) return;
    const update = () => {
      el.dataset.left = String(el.scrollLeft > 1);
      el.dataset.right = String(el.scrollWidth - el.clientWidth - el.scrollLeft > 1);
    };
    el.scrollLeft = el.scrollWidth;
    update();
    const observer = new ResizeObserver(update);
    observer.observe(el);
    el.addEventListener('scroll', update, { passive: true });
    return () => {
      observer.disconnect();
      el.removeEventListener('scroll', update);
    };
  }, [chart.length, hasScores, failed]);
  const retry = () => reload((v) => v + 1);

  return (
    <main className={`grade-page ${styles.page}`}>
      <FloatingBackHeading className="page-heading floating-back-heading--top-margin">
        성적
      </FloatingBackHeading>
      <AcademicLoading page="성적" loading={!failed && (!terms || !totals)}>
        {failed ? (
          <button onClick={retry}>성적을 불러오지 못했어요. 다시 시도</button>
        ) : !terms || !totals ? null : (
          <div className="rr-mask">
            <section>
              <div className={styles.label}>전체 평점</div>
              <div className={styles.hero}>
                <RollingNumber value={totals.jaechulScoresum ?? '–'} /> <small>/ 4.5</small>
              </div>
              <small>ⓘ 이는 성적증명서 기준으로 학적부 기준 평점은 {totals.hwakinScoresum ?? '–'}예요.</small>
              <Card className={styles.stats} isAnimated={false}>
                {Object.entries({
                  신청: [totals.applyHakjum, totals.majorApplyHakjum],
                  삭제: [totals.delHakjum, totals.majorDelHakjum],
                  취득: [totals.chidukHakjum, totals.majorChidukHakjum],
                }).map(([title, [all, major]]) => (
                  <div key={title}>
                    <small>{title} 학점</small>
                    <b>{all}</b>
                    <small>전공 {major}</small>
                  </div>
                ))}
              </Card>
            </section>
            {!semesters.length ? (
              <section>조회된 성적이 없어요.</section>
            ) : (
              <>
                <section>
                  <div className={styles.label}>
                    학기별 평점 추이
                    <button
                      className={styles.action}
                      aria-pressed={exclude}
                      onClick={() => setExclude(!exclude)}
                    >
                      {exclude ? 'F 제외' : 'F 포함'} <IonIcon name="swap-horizontal-outline" />
                    </button>
                  </div>
                  <div className={styles.tabs}>
                    {(Object.keys(modes) as Array<keyof typeof modes>).map((key) => (
                      <button key={key} aria-pressed={metric === key} onClick={() => setMetric(key)}>
                        {modes[key]} 평점
                      </button>
                    ))}
                  </div>
                  <div
                    className={`rr-block ${styles.scroll}`}
                    ref={scroll}
                    tabIndex={hasScores ? 0 : undefined}
                    role="region"
                    aria-label="학기별 평점 그래프"
                  >
                    {hasScores ? (
                      <div className={styles.chart} style={{ minWidth: 76 + (chart.length - 1) * 61 }}>
                        <Line
                          data={{
                            labels: chart.map((t) => t.name.slice(2, 4) + '-' + t.name.split(' ')[1][0]),
                            datasets: [
                              {
                                label: modes[metric],
                                data: chart.map((t) =>
                                  t[metric][basis] === '-' ? null : Number(t[metric][basis]),
                                ),
                                borderColor: color,
                                borderWidth: 2,
                                pointRadius: 4,
                                pointBackgroundColor: dark ? '#211e1e' : '#fff',
                                fill: true,
                                backgroundColor: color + (dark ? '24' : '12'),
                              },
                            ],
                          }}
                          options={{
                            color: dark ? '#fff7f6' : '#392e2d',
                            maintainAspectRatio: false,
                            animation: false,
                            layout: { padding: { right: 16, top: 22 } },
                            scales: {
                              x: { ticks, grid: { display: false } },
                              y: {
                                ticks: { ...ticks, maxTicksLimit: 5, padding: 9 },
                                suggestedMin: 2.5,
                                max: 4.5,
                                grid: { color: dark ? '#ffffff30' : '#00000010' },
                              },
                            },
                            plugins: { legend: { display: false } },
                          }}
                          plugins={[
                            {
                              id: 'scores',
                              afterDatasetsDraw(graph) {
                                const ctx = graph.ctx;
                                ctx.save();
                                ctx.fillStyle = String(graph.options.color);
                                ctx.font = 'bold 12px sans-serif';
                                ctx.textAlign = 'center';
                                graph.getDatasetMeta(0).data.forEach(({ x, y }, i) => {
                                  const score = graph.data.datasets[0].data[i];
                                  if (typeof score === 'number') ctx.fillText(score.toFixed(2), x, y - 12);
                                });
                                ctx.restore();
                              },
                            },
                          ]}
                        />
                      </div>
                    ) : (
                      <small>표시할 평점이 없어요.</small>
                    )}
                  </div>
                </section>
                <section>
                  <div className={styles.tabs}>
                    {['학기별 성적', '이수 구분별 성적'].map((label, i) => (
                      <button
                        key={label}
                        aria-pressed={byType === !!i}
                        onClick={() => {
                          setByType(!!i);
                          expand('');
                        }}
                      >
                        {label}
                      </button>
                    ))}
                  </div>
                  <div className={styles.label}>
                    {byType ? '이수 구분' : '학기'}
                    <span className={styles.scoreTitle}>평점</span>
                  </div>
                  {(byType ? categories : semesters.reverse()).map((t) => (
                    <div key={t.name} className={styles.item}>
                      <button
                        className={styles.row}
                        aria-expanded={expanded === t.name}
                        onClick={() => expand(expanded === t.name ? '' : t.name)}
                      >
                        <span>
                          {t.name}
                          <small>
                            {t.subjects.length}과목 • {t.credit === '-' ? '0' : t.credit}학점
                          </small>
                        </span>

                        <strong>{t.averageGPA[basis]}</strong>
                        <i />
                      </button>
                      {expanded === t.name && (
                        <>
                          {!byType && (
                            <div className={styles.meta}>
                              전공 {t.majorGPA[basis]} · 전공 외 {t.nonMajorGPA[basis]}
                            </div>
                          )}
                          {t.subjects.map((v, i) => {
                            const gradeText = v.getGrade.trim();
                            const grade = gradeText.split(/[ (]/)[0];
                            const mark = /^(?:[ABCD][+0]|F|NP|P)$/.test(grade) ? grade : '';
                            return (
                              <div key={i} className={styles.row}>
                                <b className={styles.badge} data-mark={mark[0]}>
                                  {mark || '–'}
                                </b>
                                <div className={styles.name}>
                                  {v.gwamokKname}
                                  <small>
                                    {[
                                      v.codeName1,
                                      v.hakjumNum + '학점',
                                      v.hakgwa,
                                      v.certname,
                                      v.retakeOpt === 'Y' && '재수강',
                                      v.retakeGetGrade != null && '삭제 예정',
                                      gradeText.slice(mark.length).trim(),
                                    ]
                                      .filter(Boolean)
                                      .join(' · ')}
                                  </small>
                                </div>
                              </div>
                            );
                          })}
                        </>
                      )}
                    </div>
                  ))}
                </section>
              </>
            )}
          </div>
        )}
      </AcademicLoading>
    </main>
  );
}
