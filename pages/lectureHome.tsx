import styles from '../components/lecture/LectureHome.module.css';
import EmptyState from '../components/common/EmptyState';
import type { CourseSchedule, CourseSubject, LectureHomeData } from '../lib/lecture/lectureHomeTypes';
import FloatingBackHeading from '../components/common/FloatingBackHeading';
import { hasKlasSession } from '../lib/core/nativeApp';
import KlasNativeBridge from '../lib/core/klasNativeBridge';
import { useState, useEffect } from 'react';
import Spacer from '../components/common/spacer';
import IonIcon from '@reacticons/ionicons';
import { KLAS } from "../lib/core/klas";
import { normalizeBuildingName } from '../lib/core/normalizeBuildingName';
import GradualBlur from "../components/common/GradualBlur";
import { calculateAttendanceStats, getAttendanceColor } from '../lib/lecture/lectureUtils';
import CampusMapSheet from '../components/common/CampusMapSheet';

const listFields = [
    'noticeList', 'cntntList', 'atendSubList', 'taskTop',
    'examTop', 'anQuizTop', 'prjctTop', 'dscsnTop'
] as const;

export default function LectureHome() {
    const [data, setData] = useState<LectureHomeData | null>(null);
    const [subjectInfo, setSubjectInfo] = useState<CourseSubject | null | undefined>(null);
    const [subjectPlaceTime, setSubjectPlaceTime] = useState<CourseSchedule | null>(null);
    const [attendExpand, setAttendExpand] = useState(true);
    const [mapSheetOpen, setMapSheetOpen] = useState(false);
    const [selectedBuilding, setSelectedBuilding] = useState<{ name: string } | null>(null);

    useEffect(() => {
        window.receivedData = function (token, subj, yearHakgi) {
            if (!hasKlasSession(token) || !subj || !yearHakgi) return;
            fetchSubjectInfo(token, subj);
            fetchSubjectPlaceTime(token, subj, yearHakgi);

            KLAS<LectureHomeData>("https://klas.kw.ac.kr/std/lis/evltn/LctrumHomeStdInfo.do", token, {
                "selectYearhakgi": yearHakgi,
                "selectSubj": subj,
                "selectChangeYn": "Y"
            })
                .then((data) => {
                    const normalized = { ...data };
                    for (const key of listFields) {
                        if (!Array.isArray(normalized[key])) normalized[key] = [];
                    }
                    setData(normalized);
                })
                .catch((error) => {
                    console.error(error);
                });
        };
    }, []);

    const fetchSubjectInfo = (token: string | null, subj: string) => {
        KLAS<{ subjList: CourseSubject[] }[]>("https://klas.kw.ac.kr/std/cmn/frame/YearhakgiAtnlcSbjectList.do", token, {})
            .then(data => {
                const subject = data.flatMap(semester => semester.subjList).find(subject => subject.value === subj);
                setSubjectInfo(subject);
            })
            .catch(error => {
                console.error(error);
            });
    }

    const fetchSubjectPlaceTime = (token: string | null, subj: string, yearHakgi: string) => {
        KLAS<CourseSchedule>("https://klas.kw.ac.kr/std/cmn/frame/LctrumSchdulInfo.do", token, {
            "selectYearhakgi": yearHakgi,
            "selectSubj": subj
        })
            .then((data) => {
                setSubjectPlaceTime(data);
            })
            .catch((error) => {
                console.error(error);
            });
    }

    const handleOpenMapSheet = (buildingName: string) => {
        if (!buildingName) return;
        setSelectedBuilding({ name: buildingName });
        setMapSheetOpen(true);
    };

    if (!data || !subjectInfo || !subjectPlaceTime) return <main>
        <Spacer y={40} className="floating-back-spacer" />
        <FloatingBackHeading as="div" className="lecture-home-heading" aria-hidden="true">
            <div className={`skeleton lecture-home-heading-placeholder tw:w-[30%] ${styles.headerPlaceholder}`} />
            <div className="skeleton tw:h-[10px] tw:w-[40%]" />
        </FloatingBackHeading>
        <Spacer y={20} />
        <div className="skeleton tw:h-[80px] tw:w-full" />
        <Spacer y={20} />
        <div className="skeleton tw:h-[80px] tw:w-full" />
        <Spacer y={20} />
        <div className="skeleton tw:h-[80px] tw:w-full" />
        <Spacer y={20} />
        <div className="skeleton tw:h-[80px] tw:w-full" />
        <Spacer y={20} />
        <div className="skeleton tw:h-[80px] tw:w-full" />
    </main>;
    const stats = calculateAttendanceStats(data.atendSubList);


    return (
        <>
            <main className="lecture-home-page">
                <Spacer y={20} className="floating-back-spacer" />
                <FloatingBackHeading as="div" className="lecture-home-heading">
                    <h2>{subjectInfo.name}</h2>
                    <span className="lecture-home-subtitle">{subjectInfo.label.split(') - ')[1]} | {subjectPlaceTime.split('/')[0]} / <span onClick={() => handleOpenMapSheet(normalizeBuildingName(subjectPlaceTime.split('/')[1]).match(/^([가-힣]+)(\d+.*)?$/)![1])} className={styles.roomLink}>{normalizeBuildingName(subjectPlaceTime.split('/')[1])}</span>
                    </span>
                </FloatingBackHeading>

                <Spacer y={30} className="lecture-home-heading-gap" />
                <h3 className="page-heading page-heading--section" onClick={() => KlasNativeBridge.openBoardList("notice", "강의 공지사항")}>강의 공지사항
                    <button className={styles.noticeLink}>
                        <IonIcon name='add-outline' />
                    </button>
                </h3>
                <Spacer y={15} />
                {data.noticeList.length > 0 ? (
                    <div className={`card non-anim ${styles.activityCard}`} id="notices" >
                        {data.noticeList.map((notice, index) => (
                            <div key={index} className="notice-item" onClick={() => KlasNativeBridge.openBoardView("notice", notice.boardNo.toString(), notice.masterNo.toString())}>
                                <span><b>{notice.title}</b></span><br />
                                <span className={styles.activityMeta}>
                                    {new Date(notice.registDt).getFullYear()}-{(new Date(notice.registDt).getMonth() + 1).toString().padStart(2, '0')}-{new Date(notice.registDt).getDate().toString().padStart(2, '0')}</span><br />
                                {index == data.noticeList.length - 1 ? null : <hr className={styles.activityDivider} />}
                            </div>
                        ))}
                    </div>
                ) : (
                    <div className={`card non-anim ${styles.emptyActivityCard}`} id="notices" >
                        <EmptyState />
                    </div>
                )}

                <Spacer y={30} />
                <div className={`lecture-home-quick-grid ${styles.quickGrid}`}>
                    {(data.cntntCmpltCnt !== 0 || data.cntntList.length !== 0) && (
                        <div onClick={() => KlasNativeBridge.openOnlineLecture()}
                            className={`card ${styles.quickAction} tw:h-[50px] tw:content-center tw:justify-between`}>
                            <span><b>강의 </b></span>
                            <span className={data.cntntCmpltCnt !== data.cntntList.length ? `${styles.count} ${styles.attention}` : styles.count}>{data.cntntCmpltCnt}/{data.cntntList.length}</span>
                        </div>
                    )}
                    {(data.taskPrsntCnt !== 0 || data.taskCnt !== 0) && (
                        <div onClick={() => KlasNativeBridge.evaluteKLASScript(`appModule.goTask()`)}
                            className={`card ${styles.quickAction} tw:h-[50px] tw:content-center tw:justify-between`}>
                            <span><b>과제 </b></span>
                            <span className={data.taskPrsntCnt !== data.taskCnt ? `${styles.count} ${styles.attention}` : styles.count}>{data.taskPrsntCnt}/{data.taskCnt}</span>
                        </div>
                    )}
                    {(data.quizPrsntCnt !== 0 || data.quizCnt) !== 0 && (
                        <div onClick={() => KlasNativeBridge.evaluteKLASScript(`appModule.goQuiz()`)}
                            className={`card ${styles.quickAction} tw:h-[50px] tw:content-center tw:justify-between`}>
                            <span><b>퀴즈 </b></span>
                            <span className={data.quizPrsntCnt !== data.quizCnt ? `${styles.count} ${styles.attention}` : styles.count}>{data.quizPrsntCnt}/{data.quizCnt}</span>
                        </div>
                    )}
                    {data.pdsCnt !== 0 && (
                        <div onClick={() => KlasNativeBridge.openBoardList("pds", "강의 자료실")}
                            className={`card ${styles.quickAction} tw:h-[50px] tw:content-center tw:justify-between`}>
                            <span><b>자료 </b></span>
                            <span className={data.pdsNewCnt == 1 ? `${styles.count} ${styles.attention}` : styles.count}>{data.pdsCnt}</span>
                        </div>
                    )}
                    {(data.examPrsntCnt !== 0 || data.examCnt !== 0) && (
                        <div onClick={() => KlasNativeBridge.evaluteKLASScript(`appModule.goExam()`)}
                            className={`card ${styles.quickAction} tw:h-[50px] tw:content-center tw:justify-between`}>
                            <span><b>시험 </b></span>
                            <span className={data.examPrsntCnt !== data.examCnt ? `${styles.count} ${styles.attention}` : styles.count}>{data.examPrsntCnt}/{data.examCnt}</span>
                        </div>
                    )}
                    {(data.prjctPrsntCnt !== 0 || data.prjctCnt !== 0) && (
                        <div onClick={() => KlasNativeBridge.evaluteKLASScript(`appModule.goPrjct()`)}
                            className={`card ${styles.quickAction} tw:h-[50px] tw:content-center tw:justify-between`}>
                            <span><b>팀프로젝트 </b></span>
                            <span className={data.prjctPrsntCnt !== data.prjctCnt ? `${styles.count} ${styles.attention}` : styles.count}>{data.prjctPrsntCnt}/{data.prjctCnt}</span>
                        </div>
                    )}
                    {(data.dscsnJoinCnt !== 0 || data.dscsnCnt) !== 0 && (
                        <div onClick={() => KlasNativeBridge.evaluteKLASScript(`appModule.goDscsn()`)}
                            className={`card ${styles.quickAction} tw:h-[50px] tw:content-center tw:justify-between`}>
                            <span><b>토론 </b></span>
                            <span className={data.dscsnJoinCnt !== data.dscsnCnt ? `${styles.count} ${styles.attention}` : styles.count}>{data.dscsnJoinCnt}/{data.dscsnCnt}</span>
                        </div>
                    )}
                    {(data.surveyPrsntCnt !== 0 || data.surveyCnt) !== 0 && (
                        <div onClick={() => KlasNativeBridge.evaluteKLASScript(`appModule.goSurvey()`)}
                            className={`card ${styles.quickAction} tw:h-[50px] tw:content-center tw:justify-between`}>
                            <span><b>설문 </b></span>
                            <span className={data.surveyPrsntCnt !== data.surveyCnt ? `${styles.count} ${styles.attention}` : styles.count}>{data.surveyPrsntCnt}/{data.surveyCnt}</span>
                        </div>
                    )}

                    <div onClick={() => KlasNativeBridge.evaluteKLASScript(`
                var link = 'https://klas.kw.ac.kr' + $("a[onclick*='BoardQnaListStdPage.do']").attr("onclick").replace("linkUrl('" , "").replace("');", "");
                location.href="https://klas.kw.ac.kr/std/lis/evltn/LctrumHomeStdPage.do";
                ${KlasNativeBridge.createInvocationScript('openPage', ['link'])}
                `)}
                        className={`card ${styles.quickAction} tw:h-[50px] tw:content-center tw:justify-between`}>
                        <span><b>묻고답하기 </b></span>
                    </div>

                    <div onClick={() => KlasNativeBridge.evaluteKLASScript(`
                var link = 'https://klas.kw.ac.kr' + $("a:contains('수강생 자료실')").attr("onclick").replace("linkUrl('" , "").replace("');", "");
                location.href="https://klas.kw.ac.kr/std/lis/evltn/LctrumHomeStdPage.do";
                ${KlasNativeBridge.createInvocationScript('openPage', ['link'])}
                `)}
                        className={`card ${styles.quickAction} tw:h-[50px] tw:content-center tw:justify-between`}>
                        <span><b>수강생 자료실 </b></span>
                    </div>

                </div>

                <Spacer y={30} />
                <h3>출석 현황</h3>
                <Spacer y={15} />

                <div className={`card non-anim ${styles.attendanceCard}`}>
                    {/* 출석률 카드 */}
                    <div className={styles.attendanceSummary}>
                        <div className={`tw:justify-between ${styles.attendanceRateRow}`}>
                            <div>
                                <span className={styles.attendanceRateLabel}>현재까지 출석률</span>
                                <h4 className={`tw:[font-weight:bold] ${styles.attendanceRate}`}>
                                    {stats.attendanceRate.toFixed(1)}%
                                </h4>
                            </div>
                        </div>

                        {/* 진행률 바 */}
                        <div className={`tw:w-full tw:h-[8px] ${styles.progressTrack}`}>
                            <div className={`tw:w-full tw:h-full ${styles.progressFill}`} style={{ background: `linear-gradient(90deg, #7099ff 0%, ${stats.attendanceRate >= 90 ? '#60a5fa' : '#ff596a'} 100%)`, transform: `scaleX(${stats.attendanceRate / 100})` }} />
                        </div>

                        {(stats.lateCount == 0 && stats.absentCount == 0) ? <span className={styles.attendanceHint}>지각과 결석이 한 번도 없어요!</span>
                            : <span className={styles.attendanceHint}>지각 {stats.lateCount}회, 결석 {stats.absentCount}회가 있어요.</span>}
                    </div>

                    {/* 주차별 상세 정보 */}
                    <div className={`tw:justify-between ${styles.attendanceToggleRow}`}>
                        <button onClick={() => setAttendExpand(!attendExpand)} className={styles.attendanceToggle}>
                            {attendExpand ? '간단히 보기' : '주차별로 보기 '} <IonIcon className={styles.toggleIcon} name={attendExpand ? 'chevron-up' : 'chevron-down'} />
                        </button>
                    </div>

                    {attendExpand && (
                        <>
                            <div className={styles.attendanceLegend}>
                                <div className={`tw:text-center ${styles.attendanceLegendItem}`}>
                                    <div className={`tw:[font-weight:bold] ${styles.attendanceDot}`} style={{ color: getAttendanceColor('O') }}>●</div>
                                    <div className={styles.attendanceLegendLabel}>출석</div>
                                </div>
                                <div className={`tw:text-center ${styles.attendanceLegendItem}`}>
                                    <div className={`tw:[font-weight:bold] ${styles.attendanceDot}`} style={{ color: getAttendanceColor('L') }}>●</div>
                                    <div className={styles.attendanceLegendLabel}>지각</div>
                                </div>
                                <div className={`tw:text-center ${styles.attendanceLegendItem}`}>
                                    <div className={`tw:[font-weight:bold] ${styles.attendanceDot}`} style={{ color: getAttendanceColor('R') }}>●</div>
                                    <div className={styles.attendanceLegendLabel}>조퇴/공결</div>
                                </div>
                                <div className={`tw:text-center ${styles.attendanceLegendItem}`}>
                                    <div className={`tw:[font-weight:bold] ${styles.attendanceDot}`} style={{ color: getAttendanceColor('X') }}>●</div>
                                    <div className={styles.attendanceLegendLabel}>결석</div>
                                </div>
                            </div>

                            {(data.atendSubList || []).map((aSubitem, index) => (
                                <div key={index} className={`tw:justify-between ${styles.attendanceWeek}`}>
                                    <span className={styles.weekLabel}>{aSubitem.weeklyseq}주차</span>
                                    <div className={`tw:justify-end ${styles.attendanceDays}`}>
                                        {[aSubitem.pgr1, aSubitem.pgr2, aSubitem.pgr3, aSubitem.pgr4].map((status, i) => (
                                            <div
                                                key={i}
                                                className={`tw:w-[20px] tw:h-[20px] tw:justify-center tw:[font-weight:bold] ${styles.attendanceDay}`} style={{ color: status ? getAttendanceColor(status) : 'var(--text-color)', background: status && status !== '-' ? `${getAttendanceColor(status)}20` : 'var(--card-background)', border: `1px solid ${status && status !== '-' ? getAttendanceColor(status) : 'var(--card-border)'}` }}
                                                title={`${i + 1}일차`}
                                           >
                                                {status === 'O' && <IonIcon name='checkmark' className={styles.attendanceIcon} />}
                                                {status === 'L' && 'L'}
                                                {status === 'X' && 'X'}
                                                {status === 'R' && 'R'}
                                                {status === 'A' && 'A'}
                                                {status === '-' && '-'}
                                            </div>
                                        ))}
                                    </div>
                                </div>
                            ))}
                        </>
                    )}
                </div>


                <Spacer y={30} />
                <h3>과제</h3>
                <Spacer y={15} />
                {data.taskTop.length > 0 ? (
                    <div className={`card non-anim ${styles.activityCard}`} id="notices" >
                        {data.taskTop.map((task, index) => (
                            <div key={index} className="notice-item" onClick={() => KlasNativeBridge.evaluteKLASScript(`appModule.goTask()`)}>
                                <span><b>{task.title}</b></span><br />
                                <span className={styles.activityMeta}>
                                    <IonIcon className={styles.activityIcon} name='time-outline' />
                                    {task.startdate.slice(4, 6) + '-' + task.startdate.slice(6, 8) + ' ' + task.startdate.slice(8, 10) + ':' + task.startdate.slice(10, 12)} ~ {task.expiredate.slice(4, 6) + '-' + task.expiredate.slice(6, 8) + ' ' + task.expiredate.slice(8, 10) + ':' + task.expiredate.slice(10, 12)}
                                </span><br />
                                <span className={styles.activityMeta}>
                                    <IonIcon className={styles.activityIcon} name='checkmark-outline' />
                                    {task.submityn === 'Y' ? '제출 완료' : '미제출'}
                                </span><br />
                                <hr className={styles.activityDivider} />
                            </div>
                        ))}
                    </div>
                ) : (
                    <div className={`card non-anim ${styles.emptyActivityCard}`} id="notices" >
                        <EmptyState />
                    </div>
                )}

                <Spacer y={30} />
                <h3>온라인시험</h3>
                <Spacer y={15} />
                {data.examTop.length > 0 ? (
                    <div className={`card non-anim ${styles.activityCard}`} id="notices" >
                        {data.examTop.map((item, index) => (
                            <div key={index} className="notice-item">
                                <span><b>{item.papernm}</b></span><br />
                                <span className={styles.activityMeta}>
                                    <IonIcon className={styles.activityIcon} name='time-outline' />
                                    {item.sdates + ' ~ ' + item.edates}
                                </span><br />
                                <span className={styles.activityMeta}>
                                    <IonIcon className={styles.activityIcon} name='checkmark-outline' />
                                    {item.submit === 'Y' ? '제출 완료' : '미제출'}
                                </span><br />
                                <hr className={styles.activityDivider} />
                            </div>
                        ))}
                    </div>
                ) : (
                    <div className={`card non-anim ${styles.emptyActivityCard}`} id="notices" >
                        <EmptyState />
                    </div>
                )
                }

                <Spacer y={30} />
                <h3>수시퀴즈</h3>
                <Spacer y={15} />
                {data.anQuizTop.length > 0 ? (
                    <div className={`card non-anim ${styles.activityCard}`} id="notices" >
                        {data.anQuizTop.map((item, index) => (
                            <div key={index} className="notice-item">
                                <span><b>{item.papernm}</b></span><br />
                                <span className={styles.activityMeta}>
                                    <IonIcon className={styles.activityIcon} name='time-outline' />
                                    {item.sdates + ' ~ ' + item.edates}
                                </span><br />
                                <span className={styles.activityMeta}>
                                    <IonIcon className={styles.activityIcon} name='checkmark-outline' />
                                    {item.submityn === 'Y' ? '제출 완료' : '미제출'}
                                </span><br />
                                <hr className={styles.activityDivider} />
                            </div>
                        ))}
                    </div>
                ) : (
                    <div className={`card non-anim ${styles.emptyActivityCard}`} id="notices" >
                        <EmptyState />
                    </div>
                )
                }

                <Spacer y={30} />
                <h3>팀프로젝트</h3>
                <Spacer y={15} />
                {data.prjctTop.length > 0 ? (
                    <div className={`card non-anim ${styles.activityCard}`} id="notices" >
                        {data.prjctTop.map((item, index) => (
                            <div key={index} className="notice-item">
                                <span><b>{item.title}</b></span><br />
                                <span className={styles.activityMeta}>
                                    <IonIcon className={styles.activityIcon} name='time-outline' />
                                    {item.sdates + ' ~ ' + item.edates}
                                </span><br />
                                <span className={styles.activityMeta}>
                                    <IonIcon className={styles.activityIcon} name='checkmark-outline' />
                                    {item.submit === 'Y' ? '제출 완료' : '미제출'}
                                </span><br />
                                <hr className={styles.activityDivider} />
                            </div>
                        ))}
                    </div>
                ) : (
                    <div className={`card non-anim ${styles.emptyActivityCard}`} id="notices" >
                        <EmptyState />
                    </div>
                )
                }

                <Spacer y={30} />
                <h3>토론</h3>
                <Spacer y={15} />
                {data.dscsnTop.length > 0 ? (
                    <div className={`card non-anim ${styles.activityCard}`} id="notices" >
                        {data.dscsnTop.map((item, index) => (
                            <div key={index} className="notice-item">
                                <span><b>{item.papernm}</b></span><br />
                                <span className={styles.activityMeta}>
                                    <IonIcon className={styles.activityIcon} name='time-outline' />
                                    {item.started + ' ~ ' + item.ended}
                                </span><br />
                                <span className={styles.activityMeta}>
                                    <IonIcon className={styles.activityIcon} name='checkmark-outline' />
                                    {item.toroncnt}
                                </span><br />
                                <hr className={styles.activityDivider} />
                            </div>
                        ))}
                    </div>
                ) : (
                    <div className={`card non-anim ${styles.emptyActivityCard}`} id="notices" >
                        <EmptyState />
                    </div>
                )
                }

                <div className="page-action-reserve lecture-home-action-reserve" />

                <div className="page-action-bar">
                    <div className="page-action-bar-inner">
                        <button onClick={() => KlasNativeBridge.openLecturePlan()} className={styles.planAction}>강의계획서</button>
                        <button data-rybbit-event="qrAttendence_clicked" onClick={() => KlasNativeBridge.openQRScan()} className={styles.attendanceAction}>QR 출석</button>

                    </div>
                    <GradualBlur
                        position="bottom"
                        height="8rem"
                        strength={1.5}
                   />
                </div>
            </main>

            <CampusMapSheet
                key={selectedBuilding?.name || 'empty'}
                open={mapSheetOpen}
                buildingName={selectedBuilding?.name}
                onClose={() => {
                    setMapSheetOpen(false);
                    setSelectedBuilding(null);
                }}
           />
        </>
    );
}
