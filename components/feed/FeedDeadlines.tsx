import styles from './FeedDeadlines.module.css';
import type { CourseDeadlines } from '../../lib/calendar/deadlineTypes';
import IonIcon from '@reacticons/ionicons';
import { Skeleton, SkeletonBox } from 'skullet/react';
import KlasNativeBridge from '../../lib/core/klasNativeBridge';
import Card from '../common/Card';
import ToggleSwitch from '../common/ToggleSwitch';
import DeadlineContent from '../calendar/DeadlineContent';

const deadlinePlaceholder = (
    <>
        <div className="feed-deadline-filter">
            <SkeletonBox width="60%" height={16} />
            <div className="switch">
                <SkeletonBox width="100%" height="100%" radius="999px" className={styles.togglePreview} />
            </div>
        </div>
        <div className="deadline-grid feed-deadline-grid--sample">
            {[0, 1, 2].map((index) => (
                <Card key={index} isAnimated={false} className={styles.courseCard}>
                    <div className="feed-deadline-sample-lines">
                        <SkeletonBox width="45%" height={18} />
                        <SkeletonBox width="70%" height={20} />
                        <SkeletonBox width="55%" height={20} />
                    </div>
                </Card>
            ))}
        </div>
    </>
);

interface FeedDeadlinesProps {
    items: CourseDeadlines[] | null;
    showToggle: boolean;
    excludeNotStarted: boolean;
    onToggle: () => void;
    yearHakgi: string | null;
}

export default function FeedDeadlines({ items, showToggle, excludeNotStarted, onToggle, yearHakgi }: FeedDeadlinesProps) {
    return (
        <Skeleton
            loading={items === null}
            label="남은 할 일 불러오는 중"
            skeleton={deadlinePlaceholder}
       >
            {items && (
                <>
                    {showToggle && (
                        <ToggleSwitch
                            label="아직 시작일이 되지 않은 항목 숨기기"
                            checked={excludeNotStarted}
                            onChange={onToggle}
                            id="exclude-not-started"
                            className="feed-deadline-filter"
                       />
                    )}
                    <div id="remaining-deadline" className="deadline-grid">
                        {items.length === 0 ? (
                            <Card title="남은 할 일" isAnimated={false} className={styles.completeCard}>
                                <div className={`tw:w-full tw:justify-center ${styles.completeMessage}`}>
                                    <IonIcon name="checkmark-circle" className={styles.completeIcon} />
                                    <span>할 일을 모두 끝냈어요!</span>
                                </div>
                            </Card>
                        ) : (
                            items.map((item) => (
                                <Card key={item.subj} className={styles.courseCard}>
                                    <div className={`tw:w-full tw:justify-between ${styles.courseHeader}`}>
                                        <b className={styles.courseName}>{item.name}</b>
                                        <div className={`tw:top-[-8px] tw:right-[-5px] ${styles.courseAction}`}>
                                            <button
                                                className={styles.courseButton}
                                                onClick={() => KlasNativeBridge.openLectureActivity(item.subj, item.name)}
                                           >
                                                강의 홈
                                            </button>
                                        </div>
                                    </div>

                                    <div onClick={() => KlasNativeBridge.evaluate('/std/lis/evltn/OnlineCntntsStdPage.do', yearHakgi!, item.subj)}>
                                        <DeadlineContent name="온라인 강의" data={item.onlineLecture} />
                                    </div>
                                    <div onClick={() => KlasNativeBridge.evaluate('/std/lis/evltn/TaskStdPage.do', yearHakgi!, item.subj)}>
                                        <DeadlineContent name="과제" data={item.task} />
                                    </div>
                                    <div onClick={() => KlasNativeBridge.evaluate('/std/lis/evltn/PrjctStdPage.do', yearHakgi!, item.subj)}>
                                        <DeadlineContent name="팀 프로젝트" data={item.teamTask} />
                                    </div>
                                </Card>
                            ))
                        )}
                    </div>
                </>
            )}
        </Skeleton>
    );
}
