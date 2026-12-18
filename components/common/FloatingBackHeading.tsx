import type { ComponentPropsWithoutRef } from 'react';
import { HeaderGradualBlur } from './GradualBlur';

type HeadingTag = 'div' | 'header' | 'h1' | 'h2' | 'h3' | 'h4' | 'h5' | 'h6';
type FloatingBackHeadingProps = ComponentPropsWithoutRef<'h2'> & { as?: HeadingTag };

export default function FloatingBackHeading({ as: Heading = 'h2', className = '', children, ...props }: FloatingBackHeadingProps) {
    return (
        <Heading className={`floating-back-heading ${className}`.trimEnd()} {...props}>
            {children}
            <span className="floating-back-heading-backdrop" aria-hidden="true">
                <HeaderGradualBlur as="span" height="100%" zIndex={0} />
            </span>
        </Heading>
    );
}
