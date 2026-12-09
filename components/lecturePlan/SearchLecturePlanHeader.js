import FloatingBackHeading from '../common/FloatingBackHeading';
import Spacer from '../common/spacer';

const SearchLecturePlanHeader = () => {
    return (
        <>
            <Spacer y={5} className="floating-back-spacer" />
            <FloatingBackHeading className="page-heading">
                강의계획서 조회
            </FloatingBackHeading>
            <Spacer y={30} />
        </>
    );
};

export default SearchLecturePlanHeader;
