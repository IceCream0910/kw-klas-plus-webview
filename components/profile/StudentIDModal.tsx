import styles from './StudentIDModal.module.css';
import type { AcademicProfile, StudentInfo } from '../../lib/profile/types';
import KlasNativeBridge from '../../lib/core/klasNativeBridge';
import { isNativeFeatureCompatible } from '../../lib/core/nativeApp';
import { useState, useEffect, useCallback } from 'react';
import { motion, useReducedMotion } from 'framer-motion';
import IonIcon from '@reacticons/ionicons';
import Spacer from '../common/spacer';

const DummyQR = ({ isDarkMode }: { isDarkMode: boolean }) => (
    <svg
        width="140"
        height="140"
        viewBox="0 0 21 21"
        fill={isDarkMode ? "#ffffff" : "#222222"}
        className={styles.sampleCode} style={{ opacity: isDarkMode ? 0.35 : 0.25 }}
    >
        {/* Top-Left Finder */}
        <rect x="0" y="0" width="7" height="7" rx="0.5" />
        <rect x="1" y="1" width="5" height="5" rx="0.3" fill={isDarkMode ? "#221a1b" : "#ffffff"} />
        <rect x="2" y="2" width="3" height="3" rx="0.2" />

        {/* Top-Right Finder */}
        <rect x="14" y="0" width="7" height="7" rx="0.5" />
        <rect x="15" y="1" width="5" height="5" rx="0.3" fill={isDarkMode ? "#221a1b" : "#ffffff"} />
        <rect x="16" y="2" width="3" height="3" rx="0.2" />

        {/* Bottom-Left Finder */}
        <rect x="0" y="14" width="7" height="7" rx="0.5" />
        <rect x="1" y="15" width="5" height="5" rx="0.3" fill={isDarkMode ? "#221a1b" : "#ffffff"} />
        <rect x="2" y="16" width="3" height="3" rx="0.2" />

        {/* Alignment & Timing patterns (horizontal/vertical lines/dots) */}
        <rect x="8" y="2" width="1" height="1" />
        <rect x="10" y="2" width="1" height="1" />
        <rect x="12" y="2" width="1" height="1" />
        <rect x="8" y="4" width="1" height="1" />
        <rect x="10" y="4" width="1" height="1" />
        <rect x="12" y="4" width="1" height="1" />
        <rect x="8" y="6" width="1" height="1" />
        <rect x="10" y="6" width="1" height="1" />
        <rect x="12" y="6" width="1" height="1" />

        <rect x="2" y="8" width="1" height="1" />
        <rect x="4" y="8" width="1" height="1" />
        <rect x="6" y="8" width="1" height="1" />
        <rect x="8" y="8" width="1" height="1" />
        <rect x="10" y="8" width="1" height="1" />
        <rect x="12" y="8" width="1" height="1" />
        <rect x="14" y="8" width="1" height="1" />
        <rect x="16" y="8" width="1" height="1" />
        <rect x="18" y="8" width="1" height="1" />

        {/* Random data nodes to simulate QR details */}
        <rect x="8" y="0" width="2" height="1" />
        <rect x="11" y="0" width="1" height="2" />
        <rect x="9" y="3" width="1" height="1" />
        <rect x="11" y="3" width="2" height="1" />
        <rect x="8" y="5" width="2" height="1" />

        <rect x="0" y="8" width="1" height="2" />
        <rect x="1" y="9" width="2" height="1" />
        <rect x="3" y="10" width="2" height="1" />
        <rect x="6" y="9" width="1" height="3" />
        <rect x="8" y="10" width="2" height="1" />
        <rect x="9" y="11" width="1" height="2" />
        <rect x="11" y="9" width="2" height="1" />
        <rect x="13" y="10" width="1" height="3" />
        <rect x="15" y="9" width="3" height="1" />
        <rect x="19" y="10" width="2" height="1" />
        <rect x="18" y="11" width="1" height="2" />

        <rect x="8" y="14" width="2" height="2" />
        <rect x="11" y="14" width="1" height="1" />
        <rect x="12" y="15" width="2" height="1" />
        <rect x="10" y="17" width="1" height="2" />
        <rect x="8" y="18" width="2" height="1" />
        <rect x="12" y="18" width="2" height="2" />
        <rect x="15" y="14" width="2" height="1" />
        <rect x="18" y="14" width="1" height="2" />
        <rect x="15" y="16" width="1" height="3" />
        <rect x="17" y="17" width="3" height="1" />
        <rect x="19" y="19" width="2" height="2" />
        <rect x="16" y="19" width="2" height="1" />
    </svg>
);

const StudentIDModal = ({ onClose, data, stdInfo }: { onClose: () => void; data: AcademicProfile; stdInfo: StudentInfo | null }) => {
    const reducedMotion = useReducedMotion();
    const [isAnimationComplete, setIsAnimationComplete] = useState(Boolean(reducedMotion));
    const [showPhoto, setShowPhoto] = useState(true);
    const [activeTab, setActiveTab] = useState<'idCard' | 'library'>('idCard'); // 'library' | 'idCard'
    const [qrValues, setQrValues] = useState({ library: '', idCard: '' });
    const [isQrRequestFailed, setIsQrRequestFailed] = useState(false);
    const [isDarkMode, setIsDarkMode] = useState(false);
    const [qrDataUrl, setQrDataUrl] = useState('');
    const [timeLeft, setTimeLeft] = useState(30);
    const [idCardTimeLeft, setIdCardTimeLeft] = useState(180);
    const [lastRequestTime, setLastRequestTime] = useState<number | null>(null);
    const [isLegacyVersion, setIsLegacyVersion] = useState(false);

    const triggerQrRequest = useCallback(() => {
        setQrValues({ library: 'pending', idCard: 'pending' });
        setQrDataUrl('');
        try {
            if (KlasNativeBridge.isAvailable('requestIdCardQRValue')) {
                KlasNativeBridge.requestIdCardQRValue();
                setIsQrRequestFailed(false);
                setLastRequestTime(Date.now());
                setIdCardTimeLeft(180);
            } else {
                setIsQrRequestFailed(true);
            }
        } catch (error) {
            console.error("Failed to request ID card QR value:", error);
            setIsQrRequestFailed(true);
        }
    }, []);

    useEffect(() => {
        if (typeof window !== "undefined") {
            const savedPhotoVisibility = localStorage.getItem('idCardShowPhoto');
            if (savedPhotoVisibility !== null) {
                setShowPhoto(JSON.parse(savedPhotoVisibility));
            }

            const mediaQuery = window.matchMedia('(prefers-color-scheme: dark)');
            setIsDarkMode(mediaQuery.matches);
            const handler = (e: MediaQueryListEvent) => setIsDarkMode(e.matches);
            mediaQuery.addEventListener('change', handler);

            const isLegacy = !isNativeFeatureCompatible("idCardQR");
            setIsLegacyVersion(isLegacy);

            window.receiveIdCardQRValue = (libraryQRValue, idCardQRValue) => {
                setQrValues({ library: libraryQRValue || '', idCard: idCardQRValue || '' });
            };

            if (!isLegacy) {
                triggerQrRequest();
            }

            return () => {
                mediaQuery.removeEventListener('change', handler);
                window.receiveIdCardQRValue = undefined;
            };
        }
    }, [triggerQrRequest]);

    useEffect(() => {
        setTimeLeft(30);
    }, [activeTab]);

    useEffect(() => {
        if (activeTab === 'idCard' && lastRequestTime) {
            const elapsed = Math.floor((Date.now() - lastRequestTime) / 1000);
            setIdCardTimeLeft(Math.max(0, 180 - elapsed));
        }
    }, [activeTab, lastRequestTime]);

    const activeQrValue = activeTab === 'idCard' ? qrValues.idCard : qrValues.library;
    const isBlurred = (activeTab === 'idCard' && isQrRequestFailed) || (activeTab === 'library' && !qrValues.library) || activeQrValue === 'pending';

    useEffect(() => {
        if (isBlurred || !activeQrValue) {
            return;
        }

        const timer = setInterval(() => {
            if (activeTab === 'library') {
                setTimeLeft((prev) => {
                    if (prev <= 1) {
                        triggerQrRequest();
                        return 30;
                    }
                    return prev - 1;
                });
            } else if (activeTab === 'idCard') {
                if (lastRequestTime) {
                    const elapsed = Math.floor((Date.now() - lastRequestTime) / 1000);
                    const remaining = Math.max(0, 180 - elapsed);
                    setIdCardTimeLeft(remaining);
                    if (remaining <= 0) {
                        triggerQrRequest();
                    }
                }
            }
        }, 1000);

        return () => clearInterval(timer);
    }, [isBlurred, activeQrValue, activeTab, lastRequestTime, triggerQrRequest]);

    const handleRefresh = () => {
        triggerQrRequest();
        setTimeLeft(30);
    };

    const formatTime = (seconds: number) => {
        const mins = Math.floor(seconds / 60);
        const secs = seconds % 60;
        return `${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`;
    };

    const togglePhotoVisibility = () => {
        const newShowPhoto = !showPhoto;
        setShowPhoto(newShowPhoto);
        localStorage.setItem('idCardShowPhoto', JSON.stringify(newShowPhoto));
    };

    useEffect(() => {
        if (!isAnimationComplete || !activeQrValue || activeQrValue === 'pending') {
            setQrDataUrl('');
            return;
        }

        // Dynamically import to ensure qrcode library is browser-only and safe from Next.js SSR
        import('qrcode').then((m) => {
            const QRCode = m.default || m;
            if (QRCode && typeof QRCode.toDataURL === 'function') {
                QRCode.toDataURL(activeQrValue, {
                    width: 250,
                    margin: 1,
                    color: {
                        dark: isDarkMode ? '#ffffff' : '#000000',
                        light: isDarkMode ? '#221a1b' : '#ffffff'
                    }
                })
                    .then(url => {
                        setQrDataUrl(url);
                    })
                    .catch(err => {
                        console.error("QR Code generation error:", err);
                    });
            } else {
                console.error("QRCode.toDataURL is not a function", m);
            }
        });
    }, [activeQrValue, isDarkMode, isAnimationComplete]);

    const overlayBg = isDarkMode ? 'rgba(34, 26, 27, 0.93)' : 'rgba(255, 255, 255, 0.93)';

    return (
        <motion.div
            initial={reducedMotion ? false : { opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: reducedMotion ? 0 : 0.2 }}
            onAnimationComplete={() => setIsAnimationComplete(true)}
            onClick={onClose}
            className={styles.overlay}
       >
            <div
                onClick={(e) => e.stopPropagation()}
                className={`${styles.card} ${styles.cardTouch} ${isAnimationComplete ? styles.cardShadow : ''}`}
           >
                <motion.div
                    initial={reducedMotion ? false : { opacity: 0 }}
                    animate={{ opacity: isAnimationComplete ? 1 : 0 }}
                    transition={{ duration: reducedMotion ? 0 : 0.25, ease: 'easeOut' }}
                    className={styles.cardBody} style={{ pointerEvents: isAnimationComplete ? 'auto' : 'none' }}
               >
                    <div className={styles.watermark} />

                    <div className={`tw:justify-between ${styles.header}`}>
                        <h2 className={styles.title}>모바일 학생증</h2>
                        <div className={styles.headerActions}>
                            <button
                                type="button"
                                onClick={onClose}
                                className={styles.close}
                           >
                                <IonIcon name="close-outline" className={styles.actionIcon} />
                            </button>
                        </div>
                    </div>

                    {data && stdInfo && (
                        <div className={`tw:h-full ${styles.identity}`}>
                            <div className={styles.identityRow}>
                                <div className={`tw:w-[90px] tw:h-[120px] ${styles.photoFrame}`}>
                                    <motion.div
                                        onClick={() => {
                                            try {
                                                if (KlasNativeBridge.isAvailable()) {
                                                    KlasNativeBridge.openPage('https://klas.kw.ac.kr/std/sys/optrn/MyNumberQrStdPage.do');
                                                } else {
                                                    window.open('https://klas.kw.ac.kr/std/sys/optrn/MyNumberQrStdPage.do', '_blank');
                                                }
                                            } catch (e) {
                                                window.open('https://klas.kw.ac.kr/std/sys/optrn/MyNumberQrStdPage.do', '_blank');
                                            }
                                        }}
                                        animate={{ rotateY: showPhoto ? 0 : 180 }}
                                        transition={{ duration: 0.6, type: 'spring', stiffness: 260, damping: 20 }}
                                        className={styles.photoFlip}
                                   >
                                        <div
                                            className={`rr-block tw:w-full tw:h-full ${styles.photoFront}`}
                                       >
                                            <img src={stdInfo!.fileUrl} className={styles.photo} alt="학생 증명사진" />
                                        </div>

                                        <div className={`tw:w-full tw:h-full tw:justify-center ${styles.photoBack}`}>
                                            <IonIcon name="person" className={styles.placeholderIcon} />
                                        </div>
                                    </motion.div>

                                    <div
                                        onClick={togglePhotoVisibility}
                                        className={`tw:bottom-[-6px] tw:right-[-6px] tw:w-[24px] tw:h-[24px] tw:justify-center tw:cursor-pointer ${styles.photoToggle}`}
                                   >
                                        <IonIcon name={showPhoto ? "eye-outline" : "eye-off-outline"} className={styles.photoToggleIcon} />
                                    </div>
                                </div>

                                <div className={styles.student}>
                                    <div className={`tw:[font-weight:800] ${styles.studentName}`}>
                                        <span className="rr-mask">{data.kname}</span>
                                    </div>
                                    <div className={`tw:[font-weight:700] ${styles.studentNumber}`}>
                                        <span className="rr-mask">{data.hakbun}</span>
                                    </div>
                                    <div className={styles.studentDetails}>
                                        <div className="tw:[font-weight:600]"><span className="rr-mask">{stdInfo!.compNm}</span></div>
                                        <div><span className="rr-mask">{data.hakgwa}</span></div>
                                        <div className={styles.enrollment}><span className="rr-mask">{data.hakjukStatu}</span></div>
                                    </div>
                                </div>
                            </div>

                            {isLegacyVersion ? (
                                <div className={styles.codeSection}>
                                    <button
                                        type="button"
                                        onClick={() => {
                                            try {
                                                if (KlasNativeBridge.isAvailable()) {
                                                    KlasNativeBridge.openLibraryQR();
                                                }
                                            } catch (e) {
                                                console.error("Failed to open library QR:", e);
                                            }
                                        }}

                                        className={`${styles.qrButton} ${styles.libraryAction}`}
                                   >
                                        <div className={styles.libraryActionLabel}>
                                            <div className={`tw:w-[32px] tw:h-[32px] tw:justify-center ${styles.libraryActionChip}`}>
                                                <IonIcon name="qr-code-outline" className={styles.actionIcon} />
                                            </div>
                                            <span className={styles.libraryActionTitle}>중앙도서관 출입증 QR 열기</span>
                                        </div>
                                        <IonIcon name="chevron-forward-outline" className={styles.chevron} />
                                    </button>
                                </div>
                            ) : (
                                <>
                                    <div className={styles.tabCapsule}>
                                        <div
                                            className={styles.tabIndicator}
                                            style={{
                                                transform: activeTab === 'idCard' ? 'translateX(0%)' : 'translateX(100%)'
                                            }}
                                       />
                                        <button
                                            type="button"
                                            className={`${styles.tabButton} ${activeTab === 'idCard' ? styles.active : ''}`}
                                            onClick={() => setActiveTab('idCard')}
                                       >
                                            학생증
                                        </button>
                                        <button
                                            type="button"
                                            className={`${styles.tabButton} ${activeTab === 'library' ? styles.active : ''}`}
                                            onClick={() => setActiveTab('library')}
                                       >
                                            도서관 출입증
                                        </button>
                                    </div>

                                    <div className={`tw:w-[200px] tw:h-[200px] tw:justify-center ${styles.qrFrame}`} style={{ background: isDarkMode ? '#221a1b' : '#ffffff', boxShadow: isDarkMode ? 'none' : '0 8px 24px rgba(0,0,0,0.06)', border: isDarkMode ? '1px solid #4a3335' : 'none' }}>
                                        <div className={`tw:w-full tw:h-full tw:justify-center ${styles.codeSurface}`} style={{ filter: isBlurred ? 'blur(6px)' : 'none', opacity: isBlurred ? 0.45 : 1 }}>
                                            {qrDataUrl ? (
                                                <img
                                                    src={qrDataUrl}
                                                    className={`rr-block ${styles.qrImage}`}

                                                    alt="QR Code"
                                               />
                                            ) : (
                                                <DummyQR isDarkMode={isDarkMode} />
                                            )}
                                        </div>

                                        {!isBlurred && activeQrValue && !qrDataUrl && (
                                            <div className={`spinner ${styles.spinnerIcon} ${styles.loadingSpinner}`} />
                                        )}

                                        {activeQrValue === 'pending' && !isQrRequestFailed && (
                                            <div className={`tw:top-[0] tw:left-[0] tw:right-[0] tw:bottom-[0] tw:justify-center ${styles.pending}`} style={{ background: overlayBg }}>
                                                <div className={`spinner ${styles.spinnerIcon} ${styles.pendingSpinner}`} style={{ borderTopColor: isDarkMode ? 'rgba(255, 255, 255, 0.1)' : 'rgba(0, 0, 0, 0.1)', borderRightColor: isDarkMode ? 'rgba(255, 255, 255, 0.1)' : 'rgba(0, 0, 0, 0.1)', borderBottomColor: isDarkMode ? 'rgba(255, 255, 255, 0.1)' : 'rgba(0, 0, 0, 0.1)', borderLeftColor: isDarkMode ? '#ff8888' : '#c70000' }} />
                                                <span className={styles.pendingLabel} style={{ color: isDarkMode ? '#cccccc' : '#666666' }}>
                                                    QR 코드를 불러오는 중...
                                                </span>
                                            </div>
                                        )}

                                        {isQrRequestFailed && (
                                            <div className={`tw:top-[0] tw:left-[0] tw:right-[0] tw:bottom-[0] tw:justify-center ${styles.codeNotice}`} style={{ background: overlayBg }}>
                                                <div className={`tw:[font-weight:800] ${styles.codeBadge}`} style={{ background: isDarkMode ? 'rgba(255, 122, 122, 0.15)' : 'rgba(199, 0, 57, 0.08)', color: isDarkMode ? '#ff8888' : '#c70000' }}>
                                                    오류 발생
                                                </div>
                                                <span className={styles.codeNote} style={{ color: isDarkMode ? '#cccccc' : '#666666' }}>
                                                    나중에 다시 시도해보세요
                                                </span>
                                            </div>
                                        )}

                                        {activeTab === 'library' && !qrValues.library && (
                                            <div className={`tw:top-[0] tw:left-[0] tw:right-[0] tw:bottom-[0] tw:justify-center ${styles.codeNotice}`} style={{ background: overlayBg }}>
                                                {isQrRequestFailed ? (
                                                    <>
                                                        <button
                                                            type="button"
                                                            onClick={() => {
                                                                try {
                                                                    if (KlasNativeBridge.isAvailable()) {
                                                                        KlasNativeBridge.openLibraryQR();
                                                                    }
                                                                } catch (e) {
                                                                    console.error("Failed to open library QR:", e);
                                                                }
                                                            }}
                                                            style={{ background: isDarkMode ? '#ff6b6b' : 'var(--button-background, #ffd2d2)', color: isDarkMode ? '#1a0507' : 'var(--button-text, #c70000)', border: isDarkMode ? 'none' : '1px solid rgba(199, 0, 0, 0.15)' }}
                                                            className={`${styles.badgeButton} ${styles.codeSettings}`}
                                                       >
                                                            QR코드 열기
                                                        </button>
                                                    </>
                                                ) : (
                                                    <>
                                                        <button
                                                            type="button"
                                                            onClick={() => {
                                                                try {
                                                                    if (KlasNativeBridge.isAvailable()) {
                                                                        KlasNativeBridge.openLibraryQRSettingsModal();
                                                                    }
                                                                } catch (e) {
                                                                    console.error("Failed to open library QR settings modal:", e);
                                                                }
                                                            }}
                                                            style={{ background: isDarkMode ? '#ff6b6b' : 'var(--button-background, #ffd2d2)', color: isDarkMode ? '#1a0507' : 'var(--button-text, #c70000)', border: isDarkMode ? 'none' : '1px solid rgba(199, 0, 0, 0.15)' }}
                                                            className={`${styles.badgeButton} ${styles.codeLink}`}
                                                       >
                                                            출입증 설정
                                                        </button>
                                                        <span className={styles.codeHint} style={{ color: isDarkMode ? '#cccccc' : '#666666' }}>
                                                            모든 정보가 정확하게<br />입력되었는지 확인해주세요.
                                                        </span>

                                                    </>
                                                )}
                                            </div>
                                        )}
                                    </div>

                                    {!isBlurred && activeQrValue && activeTab === 'library' && (
                                        <div className={`tw:justify-center tw:[font-weight:700] ${styles.codeActions}`}>
                                            <button
                                                type="button"
                                                onClick={handleRefresh}

                                                className={`${`refresh-btn`} ${styles.refresh}`}
                                                aria-label="QR 코드 새로고침"
                                           >
                                                <IonIcon name="refresh-outline" className={styles.codeActionIcon} />
                                                <span>{timeLeft}초 후 새로고침</span>
                                            </button>

                                            <span className={styles.codeSeparator}>|</span>

                                            <button
                                                type="button"
                                                onClick={() => {
                                                    try {
                                                        if (KlasNativeBridge.isAvailable()) {
                                                            KlasNativeBridge.openLibraryQRSettingsModal();
                                                        }
                                                    } catch (e) {
                                                        console.error("Failed to open library QR settings modal:", e);
                                                    }
                                                }}

                                                className={`${`refresh-btn`} ${styles.settings}`}
                                                aria-label="출입증 설정"
                                           >
                                                <IonIcon name="settings-outline" className={styles.codeActionIcon} />
                                                출입증 설정
                                            </button>
                                        </div>
                                    )}

                                    {!isBlurred && activeQrValue && activeTab === 'idCard' && (
                                        <div className={`tw:justify-center tw:h-[28px] ${styles.timer}`}>
                                            <IonIcon name="time-outline" className={styles.timerIcon} />
                                            <span>남은 시간&nbsp; {formatTime(idCardTimeLeft)}</span>
                                        </div>
                                    )}
                                </>
                            )}
                        </div>
                    )}
                </motion.div>
            </div>
        </motion.div>
    );
};

export default StudentIDModal;
