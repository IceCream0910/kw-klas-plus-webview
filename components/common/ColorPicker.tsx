import styles from './ColorPicker.module.css';
import { useState, useEffect } from 'react';
import BottomSheet from './BottomSheet';
import { HexColorPicker } from 'react-colorful';

const PRESET_COLORS = [
    '#e95d5d', // Red
    '#e88a1e', // Orange
    '#ffae00', // Yellow
    '#0aa90a', // Green
    '#5688ff', // Blue
    '#7b6dff', // Purple
    '#3a3434', // Dark
    '#a0a0a0', // Gray
];

export default function ColorPicker({ open, onDismiss, color, onChange }: { open: boolean; onDismiss: () => void; color?: string; onChange: (color: string) => void }) {
    const [selectedColor, setSelectedColor] = useState(color || PRESET_COLORS[0]);

    useEffect(() => {
        if (color) {
            setSelectedColor(color);
        }
    }, [color]);

    const handlePresetClick = (presetColor: string) => {
        setSelectedColor(presetColor);
    };

    const handleApply = () => {
        onChange(selectedColor);
        onDismiss();
    };

    return (
        <BottomSheet
            className="upper-sheet"
            open={open}
            onDismiss={onDismiss}
            nested={true}
        >
            <div className={styles.container}>
                <h3 className={styles.title}>색상 선택</h3>

                <div className={styles.presets}>
                    {PRESET_COLORS.map(c => (
                        <div
                            key={c}
                            onClick={() => handlePresetClick(c)}
                            className={styles.presetDot}
                            style={{
                                backgroundColor: c,
                                border: selectedColor.toLowerCase() === c.toLowerCase() ? '2px solid var(--text-color)' : '2px solid transparent'
                            }}
                        />
                    ))}
                    <div
                        className={styles.presetDot}
                        style={{
                            backgroundColor: selectedColor,
                            border: '2px solid var(--text-color)',
                            display: PRESET_COLORS.includes(selectedColor.toLowerCase()) ? 'none' : 'block'
                        }}
                    >
                        <span className={styles.presetCustomLabel}>★</span>
                    </div>
                </div>

                <div className={styles.canvasContainer}>
                    <HexColorPicker color={selectedColor} onChange={setSelectedColor} />
                </div>

                <div className={styles.resultContainer}>
                    <div className={styles.colorPreview} style={{ backgroundColor: selectedColor }} />
                    <span className={styles.hexText}>{selectedColor.toUpperCase()}</span>
                </div>
            </div>

            <div className='bottom-sheet-footer'>
                <BottomSheet.Close asChild>
                    <button type="button" className={styles.cancelBtn}>취소</button>
                </BottomSheet.Close>
                <button type="button" onClick={handleApply} className={styles.applyBtn}>적용</button>
            </div>
        </BottomSheet>
    );
}
