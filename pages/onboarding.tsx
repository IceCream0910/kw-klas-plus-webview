import styles from '../components/common/Onboarding.module.css';
import { useState, useEffect, useRef } from "react";
import GradualBlur from '../components/common/GradualBlur';
import Flicking from "@egjs/react-flicking";
import "@egjs/react-flicking/dist/flicking.css";
import { AnimatePresence, motion } from "framer-motion";

const slides = [
  {
    title: <>불편했던 KLAS를<br />더 편리하게.</>,
    desc: <>KLAS+는 모바일에 맞게 학사포털의<br />사용자 경험을 다시 설계했어요.</>,
    note: "⚠️ KLAS+는 개인이 개발한 것으로, 학교의 공식 앱이 아닙니다."
  },
  {
    title: <>복잡한 메뉴를<br />깔끔하게.</>,
    desc: <>자주 쓰는 메뉴를 고정하고, 필요한 메뉴는 검색.<br />도서관 출입증도 앱 하나로 빠르게.</>,
    note: ""
  },
  {
    title: <>학교 생활을 위한<br />나만의 캘린더.</>,
    desc: <>학사일정, 개인 스케줄은 물론 과제 마감기한까지,<br />대학 생활에 필요한 모든 일정을 정리해보세요.</>,
    note: ""
  },
  {
    title: <>궁금한 건<br />KLAS AI에게.</>,
    desc: <>학교 정보부터 강의 관련 현황까지 KLAS AI는 모든 걸 알고 있어요.</>,
    note: ""
  }
];

export default function Onboarding() {
  const flickingRef = useRef<Flicking | null>(null);
  const [currentSlide, setCurrentSlide] = useState(0);

  useEffect(() => {
    const interval = setInterval(() => {
      if (flickingRef.current) {
        flickingRef.current.next();
      }
    }, 5000);

    return () => {
      clearInterval(interval);
    };
  }, []);

  return (
    <main className={`tw:flex tw:items-center ${styles.page}`}>
      <Flicking
        ref={flickingRef}
        circular={true}
        className={styles.slides}
        onChanged={(e) => setCurrentSlide(e.index)}
     >
        <img src="https://i.imgur.com/bVwCc7y.png" className={styles.slideImage} alt="KLAS+ 온보딩 메인 화면" />
        <img src="https://i.imgur.com/l03QIba.png" className={styles.slideImage} alt="KLAS+ 메인 및 퀵 메뉴 설정 화면" />
        <img src="https://i.imgur.com/ZkQ6Dmp.png" className={styles.slideImage} alt="KLAS+ 대학 생활 캘린더 화면" />
        <img src="https://i.imgur.com/Y6DGppn.png" className={styles.slideImage} alt="KLAS+ AI 비서 대화 화면" />

      </Flicking>

      <GradualBlur
        target="parent"
        position="bottom"
        height="50dvh"
        strength={3}
        opacity={1}
     />

      <div className={`tw:bottom-[30dvh] tw:left-[0] tw:w-full tw:h-[25%] ${styles.fade}`} />

      <div className={`tw:w-full tw:h-[30dvh] tw:bottom-[0] ${styles.caption}`}>
        <AnimatePresence mode="wait">
          <motion.div
            key={currentSlide}
            initial={{ opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -10 }}
            transition={{ duration: 0.3 }}
         >
            <h2 className={styles.title}>{slides[currentSlide % slides.length].title}</h2>
            <p className={styles.description}>{slides[currentSlide % slides.length].desc}</p>
            <p className={styles.note}>{slides[currentSlide % slides.length].note}</p>
          </motion.div>
        </AnimatePresence>
      </div>
    </main>
  );
}