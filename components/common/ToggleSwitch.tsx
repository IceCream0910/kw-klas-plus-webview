import type { AriaRole, ChangeEvent, ChangeEventHandler, CSSProperties, ReactNode } from 'react';
import KlasNativeBridge from '../../lib/core/klasNativeBridge';

interface ToggleSwitchProps {
    checked: boolean;
    onChange?: ChangeEventHandler<HTMLInputElement>;
    label: ReactNode;
    id: string;
    disabled?: boolean;
    role?: AriaRole;
    scale?: number;
    className?: string;
    style?: CSSProperties;
}

function ToggleSwitch({
    checked,
    onChange,
    label,
    id,
    disabled = false,
    role,
    scale = 0.8,
    className,
    style
}: ToggleSwitchProps) {
    const handleChange = (e: ChangeEvent<HTMLInputElement>) => {
        if (KlasNativeBridge.isAvailable('performHapticFeedback')) {
            const feedbackType = e.target.checked ? "TOGGLE_ON" : "TOGGLE_OFF";
            KlasNativeBridge.performHapticFeedback(feedbackType);
        }
        if (onChange) {
            onChange(e);
        }
    };

    const rowClass = className ? `toggle-switch-row ${className}` : 'toggle-switch-row';
    const switchStyle: CSSProperties & { '--toggle-scale': number } = { '--toggle-scale': scale };

    return (
        <div className={rowClass} style={style}>
            <label htmlFor={id} className="toggle-switch-label">
                {label}
            </label>
            <label
                className="switch toggle-switch-control"
                style={switchStyle}
                htmlFor={id}
            >
                <input
                    id={id}
                    type="checkbox"
                    role={role}
                    checked={checked}
                    disabled={disabled}
                    onChange={handleChange}
                />
                <span className="slider"></span>
            </label>
        </div>
    );
}

export default ToggleSwitch;
