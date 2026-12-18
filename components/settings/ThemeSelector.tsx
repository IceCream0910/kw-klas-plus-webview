import KlasNativeBridge from '../../lib/core/klasNativeBridge';
import { useState, useEffect } from 'react';
import styles from './ThemeSelector.module.css';

const themes = [
    { id: 'light', label: '밝은' },
    { id: 'dark', label: '어두운' },
    { id: 'system', label: '시스템 설정' }
];

const ThemeSelector = ({ active = "system" }: { active?: string }) => {
    const [selectedTheme, setSelectedTheme] = useState('system');

    useEffect(() => {
        if (!active) return;
        setSelectedTheme(active);
    }, [active]);

    const handleThemeChange = (themeId: string) => {
        setSelectedTheme(themeId);
        if (typeof window !== 'undefined' && KlasNativeBridge) {
            KlasNativeBridge.changeAppTheme(themeId);
        }
    };

    return (
        <div className={styles.container}>
            {themes.map((theme) => (
                <div
                    key={theme.id}
                    className={styles.theme}
                    onTouchStart={(e) => e.currentTarget.style.transform = 'scale(0.98)'}
                    onTouchEnd={(e) => e.currentTarget.style.transform = 'scale(1)'}
                    onClick={() => handleThemeChange(theme.id)}
                >
                    <div className={selectedTheme === theme.id ? `${styles.preview} ${styles.selected}` : styles.preview}>
                        {theme.id === 'system' ? (
                            <>
                                <div className={`${styles.systemDark} tw:w-[50%] tw:h-full`} />
                                <div className={`${styles.systemLight} tw:w-[50%] tw:h-full`} />
                            </>
                        ) : theme.id === 'light' ? (
                            <>
                                <div className={`${styles.lightSample} tw:w-full tw:h-full`} />
                            </>
                        ) : (
                            <>
                                <div className={`${styles.darkSample} tw:w-full tw:h-full`} />
                            </>
                        )}
                        <span className={theme.id === 'light' ? `${styles.sample} ${styles.lightText}` : styles.sample}>
                            A<span className={theme.id === 'system' ? styles.lightText : undefined}>a</span>
                        </span>
                        {selectedTheme === theme.id && (
                            <div className={styles.checkmark}>✓</div>
                        )}
                    </div>
                    <span className={styles.label}>{theme.label}</span>
                </div>
            ))}
        </div>
    );
};

export default ThemeSelector;
