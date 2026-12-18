import styles from './CampusMapSheet.module.css';
import type { ReactNode, TouchEvent } from 'react';
import KlasNativeBridge from '../../lib/core/klasNativeBridge';
import React, { useCallback, useEffect, useRef, useState } from 'react';
import dynamic from 'next/dynamic';
import BottomSheet from './BottomSheet';
import { getBuildingLabel, resolveBuildingMapUrl } from './campusMapData';

function MapLoadingFallback() {
    return <div className={styles.message}>지도 로딩중...</div>;
}

function MapErrorFallback({ onRetry }: { onRetry: () => void }) {
    return (
        <div className={styles.message}>
            <span>3D 지도를 불러올 수 없어요.</span>
            <button type="button" onClick={onRetry}>다시 시도</button>
        </div>
    );
}

class MapChunkError extends Error {
    readonly retry?: () => void;

    constructor(cause: unknown, retry?: () => void) {
        super('Campus map chunk failed to load', { cause });
        this.retry = retry;
    }
}

const CampusMapCanvas = dynamic(() => import('./CampusMapCanvas'), {
    ssr: false,
    loading: ({ error, retry }) => {
        // The Pages Router reports an import failure through the loading component.
        if (error) throw new MapChunkError(error, retry);
        return <MapLoadingFallback />;
    }
});

class ErrorBoundary extends React.Component<{ onRetry: (error: unknown) => void; children: ReactNode }> {
    state: { error: unknown } = { error: null };

    static getDerivedStateFromError(error: unknown) {
        return { error };
    }

    render() {
        const { error } = this.state;
        if (error) {
            return <MapErrorFallback onRetry={() => this.props.onRetry(error)} />;
        }
        return this.props.children;
    }
}

const openExternalMap = (mapUrl: string | null) => {
    if (!mapUrl) return;
    try {
        if (KlasNativeBridge.isAvailable('openExternalLink')) {
            KlasNativeBridge.openExternalLink(mapUrl);
        } else {
            window.open(mapUrl, '_blank');
        }
    } catch (_err) {
        window.open(mapUrl, '_blank');
    }
};

function notifyNativeBottomSheet(method: 'openWebViewBottomSheet' | 'closeWebViewBottomSheet') {
    try {
        if (KlasNativeBridge.isAvailable(method)) {
            Promise.resolve(KlasNativeBridge[method]()).catch(() => {});
        }
    } catch {
        // The web sheet can still close even if the native bridge is unavailable.
    }
}

const stopPropagation = (event: TouchEvent) => event.stopPropagation();

export default function CampusMapSheet({ open, buildingName, onClose }: { open: boolean; buildingName?: string | null; onClose: () => void }) {
    const [selectedId, setSelectedId] = useState(buildingName || null);
    const [mapError, setMapError] = useState(false);
    const [retryKey, setRetryKey] = useState(0);
    const wasOpenRef = useRef(false);
    const prevCloseHandlerRef = useRef<Window['closeWebViewBottomSheet']>(undefined);
    const onCloseRef = useRef(onClose);
    onCloseRef.current = onClose;

    useEffect(() => {
        if (open) {
            setSelectedId(buildingName || null);
            // Reset an earlier failure without overriding a newly mounted canvas error.
            if (mapError) setMapError(false);
        }
    }, [open, buildingName]);

    useEffect(() => {
        if (!open || wasOpenRef.current) return;

        wasOpenRef.current = true;
        prevCloseHandlerRef.current = window.closeWebViewBottomSheet;
        window.closeWebViewBottomSheet = () => { onCloseRef.current?.(); };
        notifyNativeBottomSheet('openWebViewBottomSheet');

        return () => {
            wasOpenRef.current = false;
            if (prevCloseHandlerRef.current === undefined) {
                delete window.closeWebViewBottomSheet;
            } else {
                window.closeWebViewBottomSheet = prevCloseHandlerRef.current;
            }
            notifyNativeBottomSheet('closeWebViewBottomSheet');
        };
    }, [open]);

    const handleMapError = useCallback(() => {
        setMapError(true);
    }, []);

    const retryMap = (error?: unknown) => {
        if (error instanceof MapChunkError) error.retry?.();
        setRetryKey(key => key + 1);
        setMapError(false);
    };

    const currentLabel = getBuildingLabel(selectedId);
    const mapUrl = resolveBuildingMapUrl(selectedId);

    return (
        <BottomSheet open={open} onDismiss={onClose}>
            <div className={styles.panel}>
                <div className={styles.heading}>
                    <div>
                        <div className={styles.label}>캠퍼스맵</div>
                        <div className={styles.title}>
                            {currentLabel || '건물을 선택하세요'}
                        </div>
                    </div>
                </div>

                <div
                    onTouchStart={stopPropagation}
                    onTouchMove={stopPropagation}
                    onTouchEnd={stopPropagation}
                    className={styles.map}
                >
                    {mapError ? (
                        <MapErrorFallback onRetry={retryMap} />
                    ) : open && (
                        <ErrorBoundary key={`${buildingName}:${retryKey}`} onRetry={retryMap}>
                            <CampusMapCanvas
                                selectedId={selectedId}
                                onBuildingSelect={setSelectedId}
                                onError={handleMapError}
                            />

                            <div className={styles.hint}>
                                터치로 이동, 핀치로 확대/축소
                            </div>
                        </ErrorBoundary>
                    )}
                </div>

                <div className={styles.actions}>
                    <BottomSheet.Close asChild>
                        <button
                            className={styles.button}
                        >
                            닫기
                        </button>
                    </BottomSheet.Close>
                    <button
                        onClick={() => openExternalMap(mapUrl)}
                        disabled={!mapUrl}
                        className={`${styles.button} ${styles.primary}`}
                    >
                        지도 앱으로 열기
                    </button>
                </div>
            </div>
        </BottomSheet>
    );
}
