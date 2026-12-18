"use client";
import KlasNativeBridge from '../lib/core/klasNativeBridge';
import { useState } from "react";
import { createPortal } from "react-dom";
import { AnimatePresence } from "framer-motion";
import Header from "../components/common/header";
import ProfileCard from "../components/profile/ProfileCard";
import SearchBar from "../components/profile/SearchBar";
import FavoriteSection from "../components/profile/FavoriteSection";
import MenuSection from "../components/profile/MenuSection";
import StudentIDModal from "../components/profile/StudentIDModal";
import { menuItems, type MenuCategory } from "../lib/profile/menuItems";
import {
  useProfileData,
  useMenuSettings,
  useModalSettings
} from "../lib/profile/useProfileData";

import Spacer from "../components/common/spacer";

export default function Home() {
  const [searchTerm, setSearchTerm] = useState("");

  const { profile, totGrade } = useProfileData();
  const {
    isCardOpen,
    setIsCardOpen,
    handleCardClick
  } = useModalSettings();
  const {
    favorites,
    handleToggleFavorite
  } = useMenuSettings();

  const filteredMenuItems = menuItems.reduce<MenuCategory[]>((acc, category) => {
    const items = category.items.filter(item =>
      item.name.toLowerCase().includes(searchTerm.toLowerCase())
    );
    if (items.length > 0) {
      acc.push({ ...category, items });
    }
    return acc;
  }, []);



  const handleMenuClick = (url: string) => {
    KlasNativeBridge.openPage(url);
  };

  return (
    <main className="profile-page">
      <Header title={<h2>전체</h2>} />

      <ProfileCard
        profile={profile}
        totGrade={totGrade}
        onCardClick={handleCardClick}
      />

      <SearchBar
        searchTerm={searchTerm}
        onSearchChange={setSearchTerm}
      />

      {!searchTerm && <FavoriteSection
        menuItems={menuItems}
        favorites={favorites}
        onMenuClick={handleMenuClick}
        onFavoriteToggle={handleToggleFavorite}
      />}

      {filteredMenuItems.map((category, index) => (
        <MenuSection
          key={`category-${index}`}
          category={category}
          favorites={favorites}
          onMenuClick={handleMenuClick}
          onFavoriteToggle={handleToggleFavorite}
        />
      ))}

      {typeof document !== 'undefined' && createPortal(
        <AnimatePresence>
          {isCardOpen && profile?.data && (
            <StudentIDModal
              onClose={() => setIsCardOpen(false)}
              data={profile.data}
              stdInfo={profile.stdInfo}
            />
          )}
        </AnimatePresence>,
        document.body
      )}

      <Spacer y={80} />

    </main>
  );
}
