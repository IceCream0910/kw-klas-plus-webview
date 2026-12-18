export interface Advisor {
    kname?: string;
    email?: string;
    telNum?: string;
    labLocation?: string;
    counselTime?: string;
    homepage?: string;
}

export interface CafeteriaMeal {
    day?: string | null;
    date?: string | null;
    menu?: string | null;
}

export interface CafeteriaRestaurant {
    name?: string;
    price?: string;
    time?: string;
    weeklyMenu: CafeteriaMeal[];
}

export interface CafeteriaData {
    restaurants: CafeteriaRestaurant[];
}

export interface SchoolNotice {
    title: string;
    link?: string | null;
    createdDate?: string | null;
    author?: string | null;
}
