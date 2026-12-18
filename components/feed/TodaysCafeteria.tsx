import styles from './TodaysCafeteria.module.css';
import type { CafeteriaData, CafeteriaMeal, CafeteriaRestaurant } from '../../lib/feedTypes';
import Spacer from '../common/spacer';

const isMenuEntry = (entry: CafeteriaMeal) => entry && typeof entry === 'object';

const TodaysCafeteriaMenu = ({ data }: { data: CafeteriaData | null }) => {
  if (!Array.isArray(data?.restaurants)) return null;
  const restaurants = data.restaurants.filter(r => r && typeof r === 'object' && Array.isArray(r.weeklyMenu));

  const now = new Date();
  const todayStr = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
  const todayWeekday = now.toLocaleDateString('ko-KR', { weekday: 'long' });
  const isClosed = now.getHours() >= 14;
  const hasTodayData = restaurants.some(r => r.weeklyMenu.some(item => isMenuEntry(item) && item.date === todayStr));
  if (!hasTodayData) {
    return (
      <div>
        <p className={styles.empty}>학식 정보가 없습니다.</p>
      </div>
    );
  }


  const tomorrow = new Date(now);
  tomorrow.setDate(now.getDate() + 1);
  const tomorrowStr = `${tomorrow.getFullYear()}-${String(tomorrow.getMonth() + 1).padStart(2, '0')}-${String(tomorrow.getDate()).padStart(2, '0')}`;
  const tomorrowWeekday = tomorrow.toLocaleDateString('ko-KR', { weekday: 'long' });

  const resolveMenuForRestaurant = (restaurant: CafeteriaRestaurant) => {
    const weekly = restaurant.weeklyMenu.filter(isMenuEntry);

    const todayItem = weekly.find(item => item.date === todayStr || item.day === todayWeekday);
    const tomorrowItem = weekly.find(item => item.date === tomorrowStr || item.day === tomorrowWeekday);

    if (isClosed) {
      if (tomorrowItem) return { ...restaurant, pickedMenu: { ...tomorrowItem, isTomorrow: true } };
      if (todayItem) return { ...restaurant, pickedMenu: { ...todayItem, isTomorrow: false } };
      return { ...restaurant, pickedMenu: null };
    }

    if (todayItem) return { ...restaurant, pickedMenu: { ...todayItem, isTomorrow: false } };
    return { ...restaurant, pickedMenu: null };
  };

  const menus = restaurants.reduce<ReturnType<typeof resolveMenuForRestaurant>[]>((acc, r) => {
    const resolved = resolveMenuForRestaurant(r);
    if (resolved.pickedMenu) {
      acc.push(resolved);
    }
    return acc;
  }, []);

  const hasTomorrowData = restaurants.some(r => r.weeklyMenu.some(item => (
    isMenuEntry(item) && (item.date === tomorrowStr || item.day === tomorrowWeekday)
  )));
  const headerNote = isClosed ? (hasTomorrowData ? '오늘 학식은 종료되었어요. 내일 식단을 보여드릴게요.' : '오늘 학식은 종료되었어요.') : null;

  if (menus.length === 0) {
    return (
      <div>
        <p className={styles.empty}>학식 정보가 없습니다.</p>
      </div>
    );
  }

  const formatMenu = (menuString: unknown) => {
    if (typeof menuString !== 'string') return [];
    return menuString.split('\r\n').filter(item => item.trim() !== '');
  };

  return (
    <div>
      {headerNote && (
        <p className={styles.announcement}>{headerNote}</p>
      )}
      {menus.map((restaurant, index) => (
        <div key={index}>
          <h5>{typeof restaurant.name === 'string' ? restaurant.name : null}</h5>
          <span className={styles.details}>
            {typeof restaurant.price === 'string' ? restaurant.price : null} • {typeof restaurant.time === 'string' ? restaurant.time : null}{restaurant.pickedMenu?.isTomorrow ? ' • 내일' : ''}</span>
          <Spacer y={10} />

          {formatMenu(restaurant.pickedMenu!.menu).map((item, idx, arr) => (
            <span key={idx} className={styles.dish}>{item}{idx < arr.length - 1 && ", "}</span>
          ))}

          <Spacer y={10} />
          {index < menus.length - 1 && <hr className={styles.divider} />}
        </div >
      ))
      }

      <Spacer y={10} />
    </div >
  );
};

export default TodaysCafeteriaMenu;
