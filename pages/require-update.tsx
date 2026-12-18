import Head from 'next/head';
import Image from 'next/image';
import turtlePangi from '../components/requireUpdate/turtle-pangi.webp';
import type { MouseEvent } from 'react';
import KlasNativeBridge from '../lib/core/klasNativeBridge';
import { APP_STORES } from '../lib/landing/stores';
import styles from '../components/requireUpdate/RequireUpdate.module.css';

const playStoreUrl = APP_STORES.android.url;
const externalMethods = ['openExternalPage', 'openExternalLink'] as const;

async function openStore(event: MouseEvent<HTMLAnchorElement>) {
  const methods = externalMethods.filter(method => KlasNativeBridge.isAvailable(method));
  if (methods.length === 0) return;

  event.preventDefault();
  for (const method of methods) {
    try {
      await KlasNativeBridge[method](playStoreUrl);
      return;
    } catch (error) {
      if ((error as { code?: string } | null)?.code !== 'UNKNOWN_METHOD') break;
    }
  }

  window.location.assign(playStoreUrl);
}

export default function RequireUpdate() {
  return (
    <main className={styles.page} lang="ko">
      <Head>
        <title>KLAS+ 앱 업데이트</title>
        <meta name="robots" content="noindex" />
      </Head>
      <div className={styles.content}>
        <Image className={styles.icon} src={turtlePangi} alt="" width={90} height={90} />
        <h1>앱 업데이트가 필요해요</h1>
        <p>현재 설치된 버전은 더 이상 지원되지 않아요. 보다 안전하고 편리한 서비스를 위해 스토어에서 앱을 최신버전으로 업데이트해주세요.</p>
        <div className={styles.links}>
          <a href={playStoreUrl} onClick={openStore}>
            업데이트 하기
          </a>
        </div>
      </div>
    </main>
  );
}
