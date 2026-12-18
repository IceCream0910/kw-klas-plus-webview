import type { NextApiRequest, NextApiResponse } from 'next';
import { parse } from 'node-html-parser';

interface CafeteriaDay {
    day?: string;
    date?: string;
}

interface CafeteriaMeal extends CafeteriaDay {
    menu?: string;
}

interface CafeteriaRestaurant {
    name: string;
    price?: string;
    time?: string;
    weeklyMenu: CafeteriaMeal[];
}

export default async function handler(req: NextApiRequest, res: NextApiResponse) {
    if (req.method === 'OPTIONS') {
        return res.status(200).end();
    }

    if (req.method !== 'GET') {
        return res.status(405).json({ error: 'Method not allowed' });
    }

    try {
        const data = await getHaksik();
        if (!data) {
            return res.status(500).json({ error: 'Failed to fetch data' });
        }

        return res.status(200).json(data);
    } catch (error) {
        console.error(error);
        return res.status(500).json({ error: 'Internal server error' });
    }
}

async function getHaksik() {
    try {
        const response = await fetch('https://www.kw.ac.kr/ko/life/facility11.jsp', {
            headers: {
                'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36'
            }
        });
        const html = await response.text();

        const root = parse(html);
        const table = root.querySelector('table.tbl-list');

        if (table) {
            const headers = table.querySelectorAll('thead th');
            const days: CafeteriaDay[] = [];

            headers.forEach((header, index) => {
                if (index === 0) return;

                const day = header.querySelector('.nowDay')?.text.trim();
                const date = header.querySelector('.nowDate')?.text.trim();
                days.push({ day, date });
            });

            const menuRows = table.querySelectorAll('tbody tr');
            const restaurants: CafeteriaRestaurant[] = [];

            menuRows.forEach(row => {
                const restaurantInfo = row.querySelector('td')!;
                const restaurantName = restaurantInfo.querySelector('.dietTitle')?.text.trim();
                const price = restaurantInfo.querySelector('.dietPrice')?.text.trim();
                const time = restaurantInfo.querySelector('.dietTime')?.text.trim();

                const weeklyMenu: CafeteriaMeal[] = [];

                const menuCells = row.querySelectorAll('td');
                for (let i = 1; i < menuCells.length; i++) {
                    const menu = menuCells[i].querySelector('pre')?.text.trim();
                    weeklyMenu.push({
                        day: days[i - 1].day,
                        date: days[i - 1].date,
                        menu
                    });
                }

                restaurants.push({
                    name: restaurantName!.replace("광운대 함지마루", "").trim(),
                    price,
                    time,
                    weeklyMenu
                });
            });

            return {
                restaurants,
                weeklyMenu: restaurants[0]?.weeklyMenu || []
            };
        } else {
            console.log('식단표를 찾을 수 없습니다.');
            return null;
        }
    } catch (error) {
        console.error('에러 발생:', error.message);
        return null;
    }
}