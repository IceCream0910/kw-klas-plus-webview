import KlasNativeBridge from '../../lib/core/klasNativeBridge';
import React, { useCallback, useEffect, useRef, useState } from 'react';
import dynamic from 'next/dynamic';
import BottomSheet from './BottomSheet';
import { getBuildingLabel, resolveBuildingMapUrl } from './campusMapData';

const mapMessageStyle = {
    display: 'flex',
    flexDirection: 'column',
    alignItems: 'center',
    justifyContent: 'center',
    height: '100%',
    gap: '10px',
    color: '#6b7280'
};

function MapLoadingFallback() {
    return <div style={mapMessageStyle}>지도 로딩중...</div>;
}

function MapErrorFallback({ onRetry }) {
    return (
        <div style={mapMessageStyle}>
            <span>3D 지도를 불러올 수 없어요.</span>
            <button type="button" onClick={onRetry}>다시 시도</button>
        </div>
    );
}

class MapChunkError extends Error {
    constructor(cause, retry) {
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

class ErrorBoundary extends React.Component {
    state = { error: null };

    static getDerivedStateFromError(error) {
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

const openExternalMap = (mapUrl) => {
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

function notifyNativeBottomSheet(method) {
    try {
        if (KlasNativeBridge.isAvailable(method)) {
            Promise.resolve(KlasNativeBridge[method]()).catch(() => {});
        }
    } catch {
        // The web sheet can still close even if the native bridge is unavailable.
    }
}

const stopPropagation = (event) => event.stopPropagation();

export default function CampusMapSheet({ open, buildingName, onClose }) {
    const [selectedId, setSelectedId] = useState(buildingName || null);
    const [mapError, setMapError] = useState(false);
    const [retryKey, setRetryKey] = useState(0);
    const wasOpenRef = useRef(false);
    const prevCloseHandlerRef = useRef(undefined);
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

    const retryMap = (error) => {
        if (error instanceof MapChunkError) error.retry?.();
        setRetryKey(key => key + 1);
        setMapError(false);
    };

    const currentLabel = getBuildingLabel(selectedId);
    const mapUrl = resolveBuildingMapUrl(selectedId);

    return (
        <BottomSheet open={open} onDismiss={onClose}>
            <div style={{ padding: '4px 16px 30px 16px', pointerEvents: 'auto' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
                    <div>
                        <div style={{ fontSize: '13px', opacity: 0.6 }}>캠퍼스맵</div>
                        <div style={{ fontSize: '20px', fontWeight: 700 }}>
                            {currentLabel || '건물을 선택하세요'}
                        </div>
                    </div>
                </div>

                <div
                    onTouchStart={stopPropagation}
                    onTouchMove={stopPropagation}
                    onTouchEnd={stopPropagation}
                    style={{
                        width: '100%',
                        height: '200px',
                        background: '#e0e2e5',
                        borderRadius: '16px',
                        overflow: 'hidden',
                        border: '1px solid #d1d5db',
                        marginBottom: '16px',
                        position: 'relative',
                        touchAction: 'none'
                    }}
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

                            <div style={{
                                position: 'absolute',
                                bottom: '10px',
                                left: '50%',
                                transform: 'translateX(-50%)',
                                fontSize: '11px',
                                color: '#6b7280',
                                pointerEvents: 'none',
                                background: 'rgba(255,255,255,0.5)',
                                padding: '4px 8px',
                                borderRadius: '10px',
                            }}>
                                터치로 이동, 핀치로 확대/축소
                            </div>
                        </ErrorBoundary>
                    )}
                </div>

                <div style={{ display: 'flex', gap: '10px' }}>
                    <BottomSheet.Close asChild>
                        <button
                            style={{ background: 'var(--card-background)', color: 'var(--text-color)', padding: '15px 20px', borderRadius: '15px', fontSize: '15px', textAlign: 'center', flex: 1 }}
                        >
                            닫기
                        </button>
                    </BottomSheet.Close>
                    <button
                        onClick={() => openExternalMap(mapUrl)}
                        disabled={!mapUrl}
                        style={{ background: 'var(--button-background)', color: 'var(--text-color)', padding: '15px 20px', borderRadius: '15px', fontSize: '15px', textAlign: 'center', flex: 1 }}
                    >
                        지도 앱으로 열기
                    </button>
                </div>
            </div>
        </BottomSheet>
    );
}
