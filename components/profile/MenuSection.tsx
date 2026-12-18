import type { MenuCategory } from '../../lib/profile/menuItems';
import type { MenuItemActions } from './MenuButton';
import Spacer from '../common/spacer';
import MenuButton from './MenuButton';

const MenuSection = ({ category, favorites, onMenuClick, onFavoriteToggle }: MenuItemActions & { category: MenuCategory; favorites: string[] }) => (
    <div className="profile-menu-section">
        {category.title ? (
            <h5 className="profile-menu-heading">
                {category.title}
            </h5>
        ) : (
            <Spacer y={15} />
        )}
        {category.items.map((item, itemIndex) => (
            <MenuButton
                key={`item-${itemIndex}`}
                item={item}
                isFavorite={favorites.includes(item.url)}
                onMenuClick={onMenuClick}
                onFavoriteToggle={onFavoriteToggle}
            />
        ))}
    </div>
);

export default MenuSection;
