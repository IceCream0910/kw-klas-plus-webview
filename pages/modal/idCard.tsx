import { useDocumentClass } from '../../lib/core/useDocumentClass';
import styles from '../../components/profile/IdCardPage.module.css';
import type { AcademicProfile, StudentInfo } from '../../lib/profile/types';
import { hasKlasSession } from '../../lib/core/nativeApp';
import KlasNativeBridge from '../../lib/core/klasNativeBridge';
import { useState, useEffect } from "react";
import { KLAS } from "../../lib/core/klas";
import IonIcon from "@reacticons/ionicons";
import { motion } from "framer-motion";
import Spacer from "../../components/common/spacer";
import { SkeletonLayouts } from "../../components/common/Skeleton";

export default function IdCard() {
    useDocumentClass('id-card-body');
    const [token, setToken] = useState("");
    const [data, setData] = useState<AcademicProfile | null>(null);
    const [stdInfo, setStdInfo] = useState<StudentInfo | null>(null);
    const [showPhoto, setShowPhoto] = useState(true);

    useEffect(() => {
        if (typeof window !== "undefined") {
            window.receiveToken = function (receivedToken) {
                if (!hasKlasSession(receivedToken)) return;
                if (receivedToken) setToken(receivedToken);
            };

            const savedPhotoVisibility = localStorage.getItem('idCardShowPhoto');
            if (savedPhotoVisibility !== null) {
                setShowPhoto(JSON.parse(savedPhotoVisibility));
            }
        }
    }, [])

    useEffect(() => {
        if (!hasKlasSession(token)) return;

        KLAS<AcademicProfile>("https://klas.kw.ac.kr/std/cps/inqire/AtnlcScreHakjukInfo.do", token)
            .then((data) => {
                setData(data);
            })
            .catch((error) => {
                console.error(error);
            });

        KLAS<StudentInfo>("https://klas.kw.ac.kr/mst/lis/evltn/LrnSttusStdOne.do", token, {})
            .then((data) => {
                setStdInfo(data);
            });
    }, [token]);

    const togglePhotoVisibility = () => {
        const newShowPhoto = !showPhoto;
        setShowPhoto(newShowPhoto);
        localStorage.setItem('idCardShowPhoto', JSON.stringify(newShowPhoto));
    };

    return (
        <main className={styles.page}>
            <div className={`tw:justify-between ${styles.header}`}>
                <h2 className={styles.title}>모바일 학생증</h2>
                <button
                    onClick={() => KlasNativeBridge.closeModal()}
                    className={styles.close}
               >
                    <IonIcon name="close-outline" className={styles.closeIcon} />
                </button>
            </div>

            <Spacer y={10} />

            <motion.div
                initial={{ opacity: 0, y: 20 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: 20 }}
                transition={{ duration: 0.4 }}
           >
                {!(data && stdInfo) ? (
                    <SkeletonLayouts.IdCard />
                ) : (
                    <div className={styles.details}>
                        <div className={styles.identity}>
                            <div className={`tw:w-[100px] ${styles.photoFrame}`}>
                                <motion.div onClick={() => KlasNativeBridge.openPage('https://klas.kw.ac.kr/std/sys/optrn/MyNumberQrStdPage.do')}

                                    animate={{ rotateY: showPhoto ? 0 : 180 }}
                                    transition={{ duration: 0.6, type: 'spring', stiffness: 260, damping: 20 }}
                                    className={styles.photoFlip}
                               >
                                    <div
                                        className={`rr-block tw:w-full tw:h-full ${styles.photoFront}`}
                                       >
                                        <img src={stdInfo.fileUrl} className={styles.photo} alt="학생 증명사진" />
                                    </div>

                                    <div className={`tw:w-full tw:h-full tw:justify-center ${styles.photoBack}`}>
                                        <IonIcon name="person" className={styles.placeholderIcon} />
                                    </div>
                                </motion.div>

                                <div onClick={togglePhotoVisibility} className={`tw:bottom-[-10px] tw:right-[-10px] tw:w-[28px] tw:h-[28px] tw:justify-center tw:cursor-pointer ${styles.photoToggle}`}>
                                    <IonIcon name={showPhoto ? "eye-outline" : "eye-off-outline"} className={styles.photoToggleIcon} />
                                </div>
                            </div>

                            <div className={styles.student}>
                                <motion.div layoutId="name" className={styles.studentName}>
                                    <span className="rr-mask">{data.kname}</span>
                                </motion.div>
                                <motion.div layoutId="number" className={styles.studentNumber} style={{ opacity: 0.6 }}>
                                    <span className="rr-mask">{data.hakbun}</span>
                                </motion.div>
                                <div className={styles.studentDetails}>
                                    <div className="tw:[font-weight:600]"><span className="rr-mask">{stdInfo.compNm}</span></div>
                                    <div><span className="rr-mask">{data.hakgwa}</span></div>
                                    <div><span className="rr-mask">{data.hakjukStatu}</span></div>
                                </div>
                            </div>
                        </div>
                        <Spacer y={25} />

                        <button
                            onClick={() => KlasNativeBridge.openLibraryQR()}

                            className={`qr-btn ${styles.qrAction}`}
                       >
                            <div className={styles.qrLabel}>
                                <div className={`tw:w-[30px] tw:h-[30px] tw:justify-center ${styles.qrChip}`}>
                                    <IonIcon name="qr-code-outline" className={styles.qrIcon} />
                                </div>
                                <span className={styles.qrTitle}>QR 코드 보기</span>
                            </div>
                            <IonIcon name="chevron-forward-outline" className={styles.chevron} />
                        </button>
                    </div>
                )}
                <Spacer y={15} />
            </motion.div>
        </main >
    );
}
