import styles from './LoadingSkeleton.module.css';

interface LoadingSkeletonProps {
    type?: 'list' | 'detail';
}

const LoadingSkeleton = ({ type = 'list' }: LoadingSkeletonProps) => {
    if (type === 'list') {
        return (
            <>
                {Array.from({ length: 6 }, (_, index) => (
                    <div key={index} className={`skeleton ${styles.spacedRow} tw:h-[40px] tw:w-full`} />
                ))}
            </>
        );
    }

    if (type === 'detail') {
        return (
            <>
                <div className="skeleton tw:h-[30px] tw:w-[30%]" />
                <div className="skeleton tw:h-[10px] tw:w-[40%]" />
                <div className="tw:my-[20px]">
                    <div className="skeleton tw:h-[200px] tw:w-full" />
                </div>
                <div className={`skeleton ${styles.spacedRow} tw:h-[50px] tw:w-full`} />
                <div className="skeleton tw:h-[50px] tw:w-full" />
            </>
        );
    }

    return null;
};

export default LoadingSkeleton;
