import styles from './Ranking.module.css';

const RankingEmptyState = () => {
    return (
        <div className={`tw:left-[0] tw:right-[0] tw:top-[50%] ${styles.empty}`} >
            <h3 className="tw:text-center">
                아직 조회 가능한<br />성적 석차가 없어요!
            </h3>
        </div>
    );
};

export default RankingEmptyState;
