import styles from './TimetableHeader.module.css';
import KlasNativeBridge from '../../lib/core/klasNativeBridge';
import Header from "../common/header";
import IonIcon from '@reacticons/ionicons';

const handleYearHakgiClick = () => {
    if (typeof window !== 'undefined' && KlasNativeBridge) {
        KlasNativeBridge.openYearHakgiBottomSheet();
    }
};

const TimetableHeader = ({ yearHakgiLabel }: { yearHakgiLabel: string }) => {
    return (
        <Header
            title={
                <button
                    type="button"
                    onClick={handleYearHakgiClick}
                    className={styles.semesterButton}
               >
                    {yearHakgiLabel}
                    <IonIcon
                        name='chevron-down'
                        className={styles.chevron}
                   />
                </button>
            }
       />
    );
};

export default TimetableHeader;
