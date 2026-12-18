import type { ReactNode } from 'react';
import { Skeleton, SkeletonBox as Box, SkulletProvider } from 'skullet/react';
import Card from '../common/Card';
import styles from './Academic.module.css';

function Rows() {
  return (
    <>
      <div className={styles.label}>
        <Box width={70} height={19} />
      </div>
      {[0, 1, 2, 3, 4, 5].map((i) => (
        <div key={i} className={styles.item}>
          <div className={styles.row}>
            <div className={styles.sampleLines}>
              <Box width={116} height={19} />
              <Box width={86} height={15} />
            </div>
            <Box width={54} height={21} />
          </div>
        </div>
      ))}
    </>
  );
}

function GradePreview() {
  return (
    <>
      <section>
        <Box width={56} height={19} />
        <div className={styles.sampleHero}>
          <Box width={168} height={44} />
        </div>
        <Box width="56%" height={19} />
        <Card className={styles.stats} isAnimated={false}>
          {[0, 1, 2].map((i) => (
            <div key={i}>
              <Box width={50} height={18} />
              <Box width={36} height={22} />
              <Box width={46} height={18} />
            </div>
          ))}
        </Card>
      </section>
      <section>
        <div className={`${styles.meta} ${styles.sampleMeta}`}>
          <Box width={94} height={18} />
          <Box width={54} height={18} />
        </div>
        <div className={styles.sampleTabs}>
          <Box width="100%" height={42} radius={12} />
        </div>
        <Box width="100%" height={180} radius={12} />
      </section>
      <section>
        <div className={styles.sampleTabs}>
          <Box width="100%" height={42} radius={12} />
        </div>
        <Rows />
      </section>
    </>
  );
}

function ScholarshipPreview() {
  return (
    <>
      <section>
        <Box width={80} height={19} />
        <div className={`${styles.sampleHero} ${styles.amount}`}>
          <Box width="65%" height="80%" />
        </div>
        <div className={`${styles.meta} ${styles.sampleMeta}`}>
          <Box width={110} height={16} />
          <Box width={72} height={16} />
        </div>
      </section>
      {[0, 1, 2, 3, 4].map((i) => (
        <section key={i} className={styles.term}>
          <div className={styles.row}>
            <Box width={128} height={21} />
            <Box width={92} height={21} />
          </div>
          <div className={`${styles.row} ${styles.detail}`}>
            <Box width="44%" height={19} />
            <Box width={76} height={19} />
          </div>
        </section>
      ))}
    </>
  );
}

const previews = { 성적: <GradePreview />, 장학: <ScholarshipPreview />, 석차: <Rows /> };

export default function AcademicLoading({
  page,
  loading,
  children,
}: {
  page: keyof typeof previews;
  loading: boolean;
  children: ReactNode;
}) {
  return (
    <SkulletProvider reveal="together">
      <Skeleton loading={loading} skeleton={previews[page]} label={page + ' 불러오는 중'}>
        {loading ? null : children}
      </Skeleton>
    </SkulletProvider>
  );
}
