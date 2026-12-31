import { useEffect, useState } from 'react';

const SECOND_MS = 1_000;

/** Os segundos desde que `running` ligou; para e zera quando desliga. */
export function useElapsedSeconds(running: boolean): number {
  const [seconds, setSeconds] = useState(0);

  useEffect(() => {
    if (!running) {
      return;
    }
    const startedAt = Date.now();
    setSeconds(0);
    let timer: ReturnType<typeof setTimeout>;
    const tick = () => {
      timer = setTimeout(() => {
        setSeconds(Math.floor((Date.now() - startedAt) / SECOND_MS));
        tick();
      }, SECOND_MS);
    };
    tick();
    return () => clearTimeout(timer);
  }, [running]);

  return seconds;
}
