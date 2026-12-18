import Spacer from '../common/spacer';

const SearchLecturePlanLoadingSkeleton = () => {
    return (
        <>
            <div className="skeleton tw:h-[80px] tw:w-full" />
            <Spacer y={20} />
            <div className="skeleton tw:h-[80px] tw:w-full" />
            <Spacer y={20} />
            <div className="skeleton tw:h-[80px] tw:w-full" />
            <Spacer y={20} />
            <div className="skeleton tw:h-[80px] tw:w-full" />
            <Spacer y={20} />
            <div className="skeleton tw:h-[80px] tw:w-full" />
        </>
    );
};

export default SearchLecturePlanLoadingSkeleton;
