import type { CSSProperties, MouseEventHandler, ReactNode } from 'react';

interface CardProps {
    children?: ReactNode;
    title?: ReactNode;
    className?: string;
    style?: CSSProperties;
    onClick?: MouseEventHandler<HTMLDivElement>;
    actionButton?: ReactNode;
    isAnimated?: boolean;
}

function Card({
    children,
    title,
    className = '',
    style,
    onClick,
    actionButton,
    isAnimated = true
}: CardProps) {
    const cardClass = `card card-component-root ${isAnimated ? '' : 'non-anim'} ${className}`;

    return (
        <div className={cardClass} style={style} onClick={onClick}>
            {title && (
                <div className={`card-title card-component-title`}>
                    <span>{title}</span>
                    {actionButton}
                </div>
            )}
            {children && (
                <div className="card-content">
                    {children}
                </div>
            )}
        </div>
    );
}

export default Card;
