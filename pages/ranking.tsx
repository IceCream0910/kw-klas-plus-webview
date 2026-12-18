import AcademicLoading from '../components/academic/AcademicLoading';
import styles from '../components/academic/Academic.module.css';
import { useRanking } from '../lib/grade/useRanking';
import FloatingBackHeading from '../components/common/FloatingBackHeading';
import headingStyles from '../components/academic/ranking/Ranking.module.css';
import RankingCard, { semesterLabel } from '../components/academic/ranking/RankingCard';
import RankingEmptyState from '../components/academic/ranking/RankingEmptyState';

export default function Ranking() {
  const { rank, failed, retry } = useRanking();
  const records = rank?.slice().reverse();

  return (
    <main className={`ranking-page ${styles.page}`}>
      <FloatingBackHeading className={`page-heading floating-back-heading--top-margin ${headingStyles.heading}`}>
        석차
      </FloatingBackHeading>
      <AcademicLoading page="석차" loading={!failed && !records}>
        {failed ? (
          <button onClick={retry}>석차를 불러오지 못했어요. 다시 시도</button>
        ) : !records ? null : !records.length ? (
          <RankingEmptyState />
        ) : (
          <div className="rr-mask">
            {records.map((data) => (
              <RankingCard key={semesterLabel(data)} data={data} />
            ))}
          </div>
        )}
      </AcademicLoading>
    </main>
  );
}
