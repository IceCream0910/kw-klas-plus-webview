import { useLayoutEffect } from 'react';

export function useDocumentClass(className: string, target: 'body' | 'root' = 'body') {
    useLayoutEffect(() => {
        const element = target === 'root' ? document.documentElement : document.body;
        element.classList.add(className);
        return () => element.classList.remove(className);
    }, [className, target]);
}
