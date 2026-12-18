import type { BoardFile } from '../../lib/board/types';
import { useRouter } from "next/router";
import AttachmentIcon from './AttachmentIcon';
import styles from './BoardView.module.css';

const formatFileSize = (fileSize: BoardFile['fileSize']) => {
    if (fileSize == null || fileSize === '') return null;
    const size = Number(fileSize);
    if (!Number.isFinite(size) || size < 0) return null;
    if (size < 1024) return `${size} B`;
    if (size < 1048576) return `${(size / 1024).toFixed(2)} KB`;
    if (size < 1073741824) return `${(size / 1048576).toFixed(2)} MB`;
    return `${(size / 1073741824).toFixed(2)} GB`;
};

const AttachmentItem = ({ file }: { file: BoardFile }) => {
    const router = useRouter();
    const size = formatFileSize(file.fileSize);

    const handleDownload = () => {
        router.push(`https://klas.kw.ac.kr/${file.download}`);
    };

    return (
        <button type="button" className={styles.attachment} onClick={handleDownload}>
            <AttachmentIcon fileName={file.fileName} />
            <span className={styles.attachmentText}>
                <span className={styles.attachmentName}>{file.fileName}</span>
                {size && <span className={styles.attachmentSize}>{size}</span>}
            </span>
            <svg className={styles.downloadIcon} viewBox="0 0 24 24" fill="none" stroke="currentColor"
                strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" focusable="false">
                <path d="M12 3v11m-4-4 4 4 4-4M5 15v4a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-4" />
            </svg>
        </button>
    );
};

export default AttachmentItem;
