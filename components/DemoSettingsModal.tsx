import type { FormEvent } from 'react';
import styles from './DemoSettingsModal.module.css';
import { useEffect, useRef, useState } from 'react';
import { isDemoSession } from '../lib/core/demoSession';

type DemoSettingsType = 'library' | 'unavailable';

export default function DemoSettingsModal() {
    const [type, setType] = useState<DemoSettingsType | null>(null);
    const [saved, setSaved] = useState(false);
    const [error, setError] = useState('');
    const dialog = useRef<HTMLDialogElement | null>(null);
    useEffect(() => {
        const open = (event: Event) => {
            const detail = (event as CustomEvent<{ type?: string }>).detail;
            if (isDemoSession() && (detail?.type === 'library' || detail?.type === 'unavailable')) {
                setSaved(false);
                setError('');
                setType(detail.type);
            }
        };
        window.addEventListener('klas-demo-settings', open);
        return () => window.removeEventListener('klas-demo-settings', open);
    }, []);
    useEffect(() => { if (type) dialog.current?.showModal(); }, [type]);
    if (!type) return null;
    if (type === 'unavailable') return <dialog ref={dialog} onCancel={() => setType(null)} onClose={() => setType(null)} aria-label="데모 모드 안내" className={styles.dialog}>
        <p>데모 모드에서는 학교 페이지를 사용할 수 없어요.</p>
        <button type="button" autoFocus onClick={() => { dialog.current!.close(); setType(null); }}>확인</button>
    </dialog>;
    const save = async (event: FormEvent<HTMLFormElement>) => {
        event.preventDefault();
        if (!isDemoSession()) { dialog.current?.close(); setType(null); return; }
        const values = new FormData(event.currentTarget);
        sessionStorage.setItem('demo-library-settings', JSON.stringify({ student: values.get('student'), phone: values.get('phone') }));
        setSaved(true);
    };
    return <dialog ref={dialog} onCancel={() => setType(null)} onClose={() => setType(null)} className={styles.dialog}>
        <h2>중앙도서관 출입증 설정</h2>
        <p>데모 설정이에요. 실제 계정과 기기 설정에는 적용되지 않아요.</p>
        <form onSubmit={event => save(event).catch(() => setError('저장하지 못했어요. 다시 시도해 주세요.'))}>
            <><label>학번<input name="student" defaultValue="0000000000" inputMode="numeric" required /></label><label>전화번호<input name="phone" type="tel" required /></label></>
            <label>중앙도서관 비밀번호<input name="password" type="password" required minLength={1} /></label>
            {error && <p role="alert">{error}</p>}
            {saved && <p role="status">데모 설정을 저장했어요.</p>}
            <button type="submit">저장</button><button type="button" onClick={() => { dialog.current!.close(); setType(null); }}>닫기</button>
        </form>
    </dialog>;
}
