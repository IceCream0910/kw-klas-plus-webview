import type { CSSProperties } from 'react';
import styles from './Spacer.module.css';

interface SpacerProps {
    y: number | `env(${string})`;
    className?: string;
    style?: CSSProperties;
}

function Spacer({ y, className, style }: SpacerProps) {
    const spacing: CSSProperties & { '--spacer-height': string } = {
        '--spacer-height': typeof y === 'number' ? `${y}px` : y,
        ...style
    };

    return (
        <div className={className ? `${styles.spacer} ${className}` : styles.spacer} style={spacing} />
    );
}

export default Spacer;
