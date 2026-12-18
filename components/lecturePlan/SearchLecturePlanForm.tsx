import type { PlanDepartment, PlanOption, PlanSearchFilters } from '../../lib/lecturePlan/searchTypes';
import styles from './SearchLecturePlan.module.css';

interface SearchLecturePlanFormProps extends PlanSearchFilters {
    year: string | number;
    hakgi: string | number;
    selectedMajor: string;
    gwamokList: PlanOption[];
    hakgwaList: PlanDepartment[];
    majorList: PlanOption[];
    onYearChange: (year: string) => void;
    onHakgiChange: (term: string) => void;
    onNameChange: (name: string) => void;
    onProfessorChange: (name: string) => void;
    onGwamokChange: (code: string) => void;
    onHakgwaChange: (code: string) => void;
    onMajorChange: (code: string) => void;
    onMyToggle: (checked: boolean) => void;
    onSearch: () => void;
}

import Spacer from '../common/spacer';
import { getYearOptions } from '../../lib/lecturePlan/searchLecturePlanUtils';

const SearchLecturePlanForm = ({
    year,
    hakgi,
    name,
    professor,
    selectedGwamok,
    selectedHakgwa,
    selectedMajor,
    isMy,
    gwamokList,
    hakgwaList,
    majorList,
    onYearChange,
    onHakgiChange,
    onNameChange,
    onProfessorChange,
    onGwamokChange,
    onHakgwaChange,
    onMajorChange,
    onMyToggle,
    onSearch
}: SearchLecturePlanFormProps) => {
    const yearOptions = getYearOptions();

    return (
        <>
            <div className={`search-plan-term-row ${styles.row}`}>
                <select
                    value={year}
                    onChange={(e) => onYearChange(e.target.value)}
                    className={styles.field}
                >
                    {yearOptions.map((yearOption) => (
                        <option key={yearOption} value={yearOption}>
                            {yearOption}년
                        </option>
                    ))}
                </select>

                <select
                    value={hakgi}
                    onChange={(e) => onHakgiChange(e.target.value)}
                    className={styles.field}
                >
                    <option value={1}>1학기</option>
                    <option value={3}>여름학기</option>
                    <option value={2}>2학기</option>
                    <option value={4}>겨울학기</option>
                </select>
            </div>
            <Spacer y={10} />

            <input
                type="text"
                value={name}
                onChange={(e) => onNameChange(e.target.value)}
                placeholder="과목명"
                aria-label="과목명"
                className={styles.field}
            />
            <Spacer y={10} />

            <input
                type="text"
                value={professor}
                onChange={(e) => onProfessorChange(e.target.value)}
                placeholder="교수명"
                aria-label="교수명"
                className={styles.field}
            />
            <Spacer y={10} />

            <div className={`search-plan-filter-row ${styles.row}`}>
                <select
                    value={selectedGwamok}
                    onChange={(e) => onGwamokChange(e.target.value)}
                    className={styles.field}
                >
                    <option value="">공통과목 전체</option>
                    {gwamokList.map((item) => (
                        <option key={item.code} value={item.code}>
                            {item.codeName1}
                        </option>
                    ))}
                </select>

                <select
                    value={selectedHakgwa}
                    onChange={(e) => onHakgwaChange(e.target.value)}
                    className={styles.field}
                >
                    <option value="">학과 전체</option>
                    {hakgwaList.map((item) => (
                        <option key={item.classCode} value={item.classCode}>
                            {item.openMajorName}
                        </option>
                    ))}
                </select>

                <select
                    value={selectedMajor}
                    onChange={(e) => onMajorChange(e.target.value)}
                    className={styles.field}
                >
                    <option value="">전공 전체</option>
                    {majorList.map((item) => (
                        <option key={item.code} value={item.code}>
                            {item.codeName1}
                        </option>
                    ))}
                </select>
            </div>
            <Spacer y={10} />

            <div className={styles.toggleRow}>
                <label htmlFor="my" className={styles.toggleLabel}>
                    내가 수강한 과목 중에서 검색
                </label>
                <label className={`switch ${styles.toggle}`} aria-label="내가 수강한 과목 중에서 검색">
                    <input
                        id="my"
                        type="checkbox"
                        checked={isMy}
                        onChange={(e) => onMyToggle(e.target.checked)}
                    />
                    <span className="slider"></span>
                </label>
            </div>

            <div className="page-action-reserve" />
            <div className='page-action-bar'>
                <div className="page-action-bar-inner">
                <button
                    type="button"
                    onClick={onSearch}
                    className={styles.submit}
                >
                    조회
                </button>
                </div>
            </div>
        </>
    );
};

export default SearchLecturePlanForm;
