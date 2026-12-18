import styles from './SearchBar.module.css';
import IonIcon from '@reacticons/ionicons';

const SearchBar = ({ searchTerm, onSearchChange }: { searchTerm: string; onSearchChange: (value: string) => void }) => (
    <div className={`${styles.search} tw:justify-between tw:w-full`}>
        <div className="search-container tw:w-full" >
            <span className={`tossface ${styles.icon}`}>🔍</span>
            <input
                className={styles.input}
                placeholder={"메뉴 검색"}
                aria-label="메뉴 검색"
                value={searchTerm}
                onChange={(e) => onSearchChange(e.target.value)}
                onKeyUp={(e) => {
                    if (e.key === 'Enter') {
                        e.currentTarget.blur();
                    }
                }}
            />
        </div>
    </div>
);

export default SearchBar;
