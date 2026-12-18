import type { CSSProperties, ReactNode } from 'react';
import { Drawer } from 'vaul';

interface BottomSheetProps {
    open: boolean;
    onDismiss?: () => void;
    children?: ReactNode;
    draggable?: boolean;
    className?: string;
    style?: CSSProperties;
    nested?: boolean;
    title?: ReactNode;
}

export default function BottomSheet({
    open,
    onDismiss,
    children,
    draggable = true,
    className = '',
    style = {},
    nested = false,
    title = ''
}: BottomSheetProps) {
    const RootComponent = nested ? Drawer.NestedRoot : Drawer.Root;

    return (
        <RootComponent
            open={open}
            onOpenChange={(isOpen) => {
                if (!isOpen && onDismiss) {
                    onDismiss();
                }
            }}
            dismissible={draggable}
        >
            <Drawer.Portal>
                <Drawer.Overlay className={`vaul-overlay ${className === 'upper-sheet' ? 'upper-sheet-overlay' : ''}`} />
                <Drawer.Content
                    className={`vaul-content ${className}`}
                    style={style}
                    aria-describedby={undefined}
                    {...(!title ? { 'aria-labelledby': undefined } : {})}
                >
                    {draggable && <Drawer.Handle />}
                    {title && <Drawer.Title className="tw:mb-[30px]">{title}</Drawer.Title>}
                    {children}
                </Drawer.Content>
            </Drawer.Portal>
        </RootComponent>
    );
}

BottomSheet.Close = Drawer.Close;
