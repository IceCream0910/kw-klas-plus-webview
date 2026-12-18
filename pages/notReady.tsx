import styles from '../components/common/FreshmanWelcome.module.css';
import KlasNativeBridge from '../lib/core/klasNativeBridge';
import React from 'react';
import Image from 'next/image';
import Header from '../components/common/header';
import Spacer from '../components/common/spacer';
import IonIcon from '@reacticons/ionicons';

export default function FreshmanWelcome() {
  const goFreshmanGuide = () => {
    KlasNativeBridge.openPage('https://www.kw.ac.kr/ko/life/notice.jsp?BoardMode=view&DUID=51851&tpage=1&searchKey=1&searchVal=&srCategoryId='); //매년 신입생 학사 안내 공지 링크로 변경
  };

  return (
    <div className={styles.welcome}>
      <Header title={<Image src="/klasplus_icon_foreground_red.png" alt="Logo" width={40} height={40} className={styles.logo} />} />

      <div className={`tw:h-[90dvh] tw:justify-center ${styles.content}`}>
        <h1 className={`tossface ${styles.emoji}`}>🎉</h1>
        <Spacer y={16} />

        <h2 className={styles.title}>
          입학을 진심으로 축하해요!
        </h2>

        <p className={`tw:text-center ${styles.description}`}>
          설레는 첫 학기를 준비하고 계시군요!<br />
          아쉽게도 아직 수강 정보가 없어 KLAS+를 사용할 수 없어요. 첫 학기의 수강신청이 끝나면 모든 기능을 사용할 수 있어요.
        </p>
      </div>

      <button
        onClick={() => KlasNativeBridge.openPage('https://klas.kw.ac.kr/std/cps/atnlc/LectrePlanStdPage.do')}
        className={`tw:fixed tw:bottom-[90px] tw:left-[50%] ${styles.planButton}`}
     >
        <IonIcon name="search-outline" className={styles.actionIcon} />강의계획서 조회
      </button>

      <button
        onClick={goFreshmanGuide}
        className={`tw:fixed tw:bottom-[30px] tw:left-[50%] ${styles.guideButton}`}
     >
        <IonIcon name="school" className={styles.actionIcon} /> 신입생 학사 안내 보러가기
      </button>
    </div>
  );
}
