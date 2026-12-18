import styles from './BoardView.module.css';

const fileTypes = [
    {
        extensions: ['pdf'],
        color: styles.pdfIcon,
        drawing: <path d="M6 5h9l3 3v11H6zM10 15l2-5 2 5m-3.5-1.5h3" />,
    },
    {
        extensions: ['hwp', 'hwpx', 'doc', 'docx', 'odt', 'rtf', 'txt', 'md'],
        color: styles.documentIcon,
        drawing: <path d="M6 4h8l4 4v12H6zM14 4v5h4M9 13h6m-6 3h6" />,
    },
    {
        extensions: ['xls', 'xlsx', 'xlsm', 'ods', 'csv', 'tsv'],
        color: styles.spreadsheetIcon,
        drawing: <path d="M4 5h16v14H4zM4 10h16M4 14h16M10 10v9m5-9v9" />,
    },
    {
        extensions: ['ppt', 'pptx', 'odp', 'key'],
        color: styles.slidesIcon,
        drawing: <path d="M4 5h16v11H4zM12 16v4m-4 0h8M8 12l3-3 2 2 3-3" />,
    },
    {
        extensions: ['png', 'jpg', 'jpeg', 'gif', 'webp', 'svg', 'bmp', 'heic', 'heif', 'avif', 'tif', 'tiff'],
        color: styles.imageIcon,
        drawing: <><rect x="4" y="5" width="16" height="14" rx="2" /><circle cx="9" cy="9.5" r="1" /><path d="m5 17 4-4 3 2 4-5 4 5" /></>,
    },
    {
        extensions: ['zip', '7z', 'rar', 'tar', 'gz', 'tgz', 'bz2', 'xz', 'alz', 'egg'],
        color: styles.archiveIcon,
        drawing: <><rect x="5" y="4" width="14" height="16" rx="2" /><path d="M12 4v3m0 2v2m0 2v2" /><rect x="10" y="15" width="4" height="3" rx="1" /></>,
    },
    {
        extensions: ['mp3', 'm4a', 'aac', 'wav', 'flac', 'ogg'],
        color: styles.audioIcon,
        drawing: <><path d="M10 16V6l9-2v10" /><ellipse cx="7.5" cy="16.5" rx="2.5" ry="2" /><ellipse cx="16.5" cy="14.5" rx="2.5" ry="2" /></>,
    },
    {
        extensions: ['mp4', 'mov', 'mkv', 'avi', 'webm', 'm4v'],
        color: styles.videoIcon,
        drawing: <><rect x="4" y="5" width="16" height="14" rx="2" /><path d="m10 9 5 3-5 3z" /></>,
    },
];

const defaultType = {
    color: styles.genericIcon,
    drawing: <path d="M6 4h8l4 4v12H6zM14 4v5h4" />,
};

export default function AttachmentIcon({ fileName }: { fileName?: string }) {
    const extension = /\.([^.]+)$/.exec(fileName?.trim() ?? '')?.[1].toLowerCase();
    const { color, drawing } = fileTypes.find(({ extensions }) => extensions.includes(extension!)) ?? defaultType;

    return (
        <span className={`${styles.attachmentIcon} ${color}`} aria-hidden="true">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7"
                strokeLinecap="round" strokeLinejoin="round" focusable="false">
                {drawing}
            </svg>
        </span>
    );
}
