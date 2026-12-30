'use client';

import { useEffect, useEffectEvent, useRef } from 'react';

import type { UpdateTracked } from './suggestion-reading';
import type { Tracked } from './suggestion-tracking';

/** O intervalo entre uma parte e a seguinte. */
export const REVEAL_INTERVAL_MS = 250;
/** O tempo em que o que já chegou tem de estar na tela; a fila grande encurta o intervalo. */
export const CATCH_UP_MS = 3_000;

export interface RevealParams {
  readonly tracked: Tracked;
  readonly paused: boolean;
  readonly setTracked: UpdateTracked;
}

interface Queue {
  readonly arrived: number;
  readonly shown: number;
  readonly paused: boolean;
}

/**
 * Mostra uma a uma, em ordem, as partes que já chegaram.
 *
 * WHY: a parte nova e a retomada da pausa reabrem o prazo de alcançar a fila, porque o prazo vencido na pausa
 * despejaria tudo de uma vez. A primeira parte e a que chega sozinha depois do intervalo não esperam; a fila sempre
 * passa pelo temporizador, para não encadear atualizações no mesmo quadro.
 */
export function useReveal({ tracked, paused, setTracked }: RevealParams): void {
  const arrived = tracked.parts.length;
  const { shown } = tracked;
  const deadline = useRef(0);
  const lastShownAt = useRef(0);
  const previous = useRef({ arrived: 0, paused: false });

  const showNext = useEffectEvent(() => {
    lastShownAt.current = Date.now();
    setTracked((before) => ({ ...before, shown: before.shown + 1 }));
  });

  const restartDeadline = useEffectEvent((queue: Queue) => {
    const before = previous.current;
    if (before.arrived !== queue.arrived || before.paused !== queue.paused) {
      deadline.current = Date.now() + CATCH_UP_MS;
    }
    previous.current = { arrived: queue.arrived, paused: queue.paused };
  });

  const scheduleNext = useEffectEvent((queue: Queue) => {
    restartDeadline(queue);
    const queued = queue.arrived - queue.shown;
    if (queue.paused || queued <= 0) {
      return;
    }
    const now = Date.now();
    const left = Math.max(0, deadline.current - now);
    const step = Math.min(REVEAL_INTERVAL_MS, left / queued);
    const wait = lastShownAt.current + step - now;
    if (queue.shown === 0 || (queued === 1 && wait <= 0)) {
      showNext();
      return;
    }
    const timer = setTimeout(showNext, Math.max(0, wait));
    return () => clearTimeout(timer);
  });

  useEffect(
    () => scheduleNext({ arrived, shown, paused }),
    [arrived, shown, paused],
  );
}
