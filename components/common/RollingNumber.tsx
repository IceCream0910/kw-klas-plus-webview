import styles from './RollingNumber.module.css';

export default function RollingNumber({ value }: { value: string | number | null | undefined }) {
  const text = String(value ?? '–');
  let position = 0;
  return (
    <span className={styles.number} key={text}>
      {Array.from(text, (char, i) => {
        if (!/\d/.test(char)) return char;
        const delay = Math.min(position++, 9) * 32;
        const previous = [3, 2, 1].map((step) => (Number(char) + 10 - step) % 10).join('\n');
        return (
          <span className={styles.window} key={i}>
            <span className={styles.digit} style={{ animationDelay: delay + 'ms' }}>
              <span aria-hidden="true" className={styles.previous} data-values={previous} />
              {char}
            </span>
          </span>
        );
      })}
    </span>
  );
}
