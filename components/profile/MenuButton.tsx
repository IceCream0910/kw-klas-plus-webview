import styles from './MenuButton.module.css';
import type { MenuItem } from '../../lib/profile/menuItems';
import IonIcon from '@reacticons/ionicons';

export interface MenuItemActions {
    onMenuClick: (url: string) => void;
    onFavoriteToggle: (item: MenuItem) => void;
}

interface MenuButtonProps extends MenuItemActions { item: MenuItem; isFavorite: boolean }

const MenuButton = ({ item, isFavorite, onMenuClick, onFavoriteToggle }: MenuButtonProps) => (
    <button className="profile-menu-button" onClick={() => onMenuClick(item.url)}>
        <span className="tossface">{item.icon}</span>
        <span>{item.name}</span>
        {item.badge && (
            <span className={styles.badge}>
                {item.badge}
            </span>
        )}
        <span
            role="button"
            tabIndex={0}
            onClick={(e) => {
                e.stopPropagation();
                onFavoriteToggle(item);
            }}
            onKeyDown={(e) => {
                if (e.key === 'Enter' || e.key === ' ') {
                    e.stopPropagation();
                    e.preventDefault();
                    onFavoriteToggle(item);
                }
            }}
            className={`tw:cursor-pointer ${styles.favorite}`} style={{ opacity: isFavorite ? '.8' : '.5', color: isFavorite ? 'var(--red)' : 'inherit' }}
        >
            <IonIcon name={isFavorite ? 'star' : 'star-outline'} />
        </span>
    </button>
);

export default MenuButton;
