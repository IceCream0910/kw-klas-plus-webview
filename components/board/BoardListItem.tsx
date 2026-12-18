import type { BoardPost } from '../../lib/board/types';
import styles from './BoardView.module.css';
import { useRouter } from "next/router";

const BoardListItem = ({ item }: { item: BoardPost }) => {
    const router = useRouter();

    const handleClick = () => {
        router.push(`/boardView?boardNo=${item.boardNo}&masterNo=${item.masterNo}`);
    };

    return (
        <button
            key={item.sortOrdr}
            onClick={handleClick}
            className={styles.listItem}
        >
            <span className={styles.listTitle}>{item.title}</span><br />
            <span className={styles.listMeta}>
                {item.userNm} | {item.registDt.substring(0, 10)}
            </span>
        </button>
    );
};

export default BoardListItem;
