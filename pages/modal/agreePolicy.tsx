import styles from '../../components/legal/AgreePolicy.module.css';
import { useDocumentClass } from '../../lib/core/useDocumentClass';
import KlasNativeBridge from '../../lib/core/klasNativeBridge';
import IonIcon from "@reacticons/ionicons";
import Spacer from "../../components/common/spacer";

export default function AgreePolicy() {
    useDocumentClass('agree-policy-body');
    return (
        <main>
            <h2 className="policy-heading">변경된 개인정보 처리방침에<br />동의해주세요.</h2>
            <Spacer y={10} />
            <span className={styles.description}>
                {process.env.NEXT_PUBLIC_LATEST_POLICY_DATE}에 개인정보 처리방침이 개정되었어요. 서비스 이용을 위해 다시 동의가 필요해요.
            </span>
            <Spacer y={10} />
            <span onClick={() => KlasNativeBridge.openExternalPage("https://klasplus.yuntae.in/privacy")}>개인정보 처리방침 전문 <IonIcon name="chevron-forward" className={styles.chevron} /></span>
            <Spacer y={20} />

            <div className={`bottom-sheet ${styles.actions}`} >
                <button className={styles.agree} onClick={() => {
                    localStorage.setItem("policyAgreeDate", process.env.NEXT_PUBLIC_LATEST_POLICY_DATE!);
                    KlasNativeBridge.closeModal();
                }}>동의</button>
            </div>
        </main >
    );
}
