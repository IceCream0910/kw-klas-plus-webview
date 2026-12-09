import { HeaderGradualBlur } from './GradualBlur';

export default function FloatingBackHeading({ as: Heading = 'h2', className = '', children, ...props }) {
    return (
        <Heading className={`floating-back-heading ${className}`.trimEnd()} {...props}>
            {children}
            <span className="floating-back-heading-backdrop" aria-hidden="true">
                <HeaderGradualBlur as="span" height="100%" zIndex={0} />
            </span>
        </Heading>
    );
}
