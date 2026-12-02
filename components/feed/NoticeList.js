import KlasNativeBridge from '../../lib/core/klasNativeBridge';
import { SkeletonLayouts } from '../common/Skeleton';

export function isValidNoticeRow(item) {
    return item && typeof item === 'object' && typeof item.title === 'string' && item.title.trim().length > 0;
}

function NoticeList({ notices, isLoading, error = false }) {
    if (isLoading) {
        return <SkeletonLayouts.NoticeList />;
    }

    const validNotices = Array.isArray(notices) ? notices.filter(isValidNoticeRow) : [];
    if (error || validNotices.length === 0) {
        return (
            <div style={{
                width: '100%',
                display: 'flex',
                flexDirection: 'column',
                gap: '10px',
                alignItems: 'center',
                justifyContent: 'center',
                opacity: '.5'
            }}>
                <span>{error ? '공지사항을 불러오지 못했어요.' : '최근 공지사항이 없습니다!'}</span>
            </div>
        );
    }

    return (
        <>
            {validNotices.slice(0, 6).map((notice, index) => (
                <div
                    key={index}
                    className="notice-item"
                    onClick={() => {
                        if (typeof notice.link === 'string' && notice.link) KlasNativeBridge.openPage(notice.link);
                    }}
                >
                    <span>
                        <b>{notice.title.replace("신규게시글", "").replace("Attachment", "")}</b>
                    </span>
                    <br />
                    <span style={{ opacity: 0.6, fontSize: '12px' }}>
                        {typeof notice.createdDate === 'string' ? notice.createdDate : null} · {typeof notice.author === 'string' ? notice.author : null}
                    </span>
                    {index !== 5 && <hr style={{ opacity: 0.3 }} />}
                </div>
            ))}
        </>
    );
}

export default NoticeList;
