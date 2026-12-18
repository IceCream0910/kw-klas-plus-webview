import { useState } from 'react';
import styles from '../Academic.module.css';
import detail from './Ranking.module.css';
import type { RankingRecord } from '../../../lib/grade/useRanking';

export const semesterLabel = (data: RankingRecord) => `${data.thisYear}학년도 ${data.hakgi}학기`;

export function topPercent(data: RankingRecord) {
  const rank = Number(data.classOrder);
  const size = Number(data.manNum);
  if (!Number.isInteger(rank) || !Number.isInteger(size) || rank < 1 || size < rank) return null;
  const percent = (rank / size) * 100;
  return percent < 0.1 ? '상위 0.1% 미만' : `상위 ${percent.toFixed(1)}%`;
}

export default function RankingCard({ data }: { data: RankingRecord }) {
  const [open, setOpen] = useState(false);
  return (
    <div className={styles.item}>
      <button className={styles.row} aria-expanded={open} onClick={() => setOpen(!open)}>
        <span>
          {semesterLabel(data)}
          <small>
            평점 {data.applyPoint} • {data.applyHakjum}학점
          </small>
        </span>
        <strong className={detail.rank}>
          {data.classOrder || '–'}위 <small>/ {data.manNum || '–'}명</small>
        </strong>
        <i />
      </button>
      {open && (
        <div className={detail.details}>
          {topPercent(data) && <b>{topPercent(data)}</b>}
          <span>
            총점 <b>{data.applySum}</b>
          </span>
          <span>
            백분율 <b>{data.pcnt}</b>
          </span>
        </div>
      )}
    </div>
  );
}
