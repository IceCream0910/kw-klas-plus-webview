import FloatingBackHeading from '../common/FloatingBackHeading';
import Spacer from '../common/spacer';

const SearchLecturePlanHeader = () => {
    return (
        <>
            <FloatingBackHeading className="page-heading floating-back-heading--top-margin">
                강의계획서 조회
            </FloatingBackHeading>
            <Spacer y={30} />
        </>
    );
};

export default SearchLecturePlanHeader;
