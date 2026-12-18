import type { BoardLink } from '../../lib/board/types';
import Link from 'next/link';
import IonIcon from '@reacticons/ionicons';
import styles from './BoardView.module.css';

const NavigationLink = ({ post, direction, icon }: { post?: BoardLink | null; direction: string; icon: 'chevron-back-outline' | 'chevron-forward-outline' }) => {
    if (!post) return null;

    return (
        <Link
            className={styles.navigationLink}
            href={{
                pathname: '/boardView',
                query: { boardNo: post.boardNo, masterNo: post.masterNo },
            }}
            prefetch={false}
            draggable={false}
            onContextMenu={(event) => event.preventDefault()}
        >
            <span className={styles.direction}>{direction}</span>
            <span className={styles.postTitle}>{post.title}</span>
            <IonIcon className={styles.navigationIcon} name={icon} aria-hidden="true" />
        </Link>
    );
};

const BoardNavigation = ({ prevPost, nextPost }: { prevPost?: BoardLink | null; nextPost?: BoardLink | null }) => {
    if (!prevPost && !nextPost) return null;

    return (
        <nav aria-label="게시글 이동" className={styles.navigation}>
            <NavigationLink post={prevPost} direction="이전 글" icon="chevron-back-outline" />
            <NavigationLink post={nextPost} direction="다음 글" icon="chevron-forward-outline" />
        </nav>
    );
};

export default BoardNavigation;
