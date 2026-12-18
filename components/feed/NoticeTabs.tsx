import styles from './NoticeTabs.module.css';
const tabs = [
    { id: "", label: "전체" },
    { id: "1", label: "학사" }
];

function NoticeTabs({ activeTab, onTabChange }: { activeTab: string; onTabChange: (id: string) => void }) {
    return (
        <div className={`tw:top-[10px] tw:right-[10px] ${styles.tabs}`}>
            {tabs.map((tab) => (
                <div
                    key={tab.id}
                    onClick={() => onTabChange(tab.id)}
                    className={`tw:cursor-pointer ${styles.tab}`} style={{ background: activeTab === tab.id ? 'var(--button-background)' : 'transparent', color: activeTab === tab.id ? 'var(--button-text)' : 'var(--text-color)' }}
               >
                    {tab.label}
                </div>
            ))}
        </div>
    );
}

export default NoticeTabs;
