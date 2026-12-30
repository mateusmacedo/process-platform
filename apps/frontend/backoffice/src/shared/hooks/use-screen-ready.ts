'use client';

import { useEffect, useRef } from 'react';

import { MAX_DURATION_MS, reportMeasure } from '@/shared/api/client-events';

/** O começo da navegação que ainda nenhuma tela mediu; no primeiro carregamento, o começo do documento. */
let navigationStartedAt: number | null = 0;

/** O clique que trocou de rota, avisado pela instrumentação do cliente. */
export function markNavigationStart(): void {
  navigationStartedAt = performance.now();
}

function takeNavigationStart(): number {
  const startedAt = navigationStartedAt ?? performance.now();
  navigationStartedAt = null;
  return startedAt;
}

/**
 * Mede quanto a tela levou para mostrar os dados: do clique que a abriu, ou do carregamento do documento, até `pending`
 * virar falso. Uma medida por montagem; cada tela usa o gancho uma vez, onde já decide entre carregar e mostrar.
 */
export function useScreenReady(pending: boolean): void {
  const startedAt = useRef<number | null>(null);
  const reported = useRef(false);

  useEffect(() => {
    startedAt.current ??= takeNavigationStart();
    if (pending || reported.current) {
      return;
    }
    reported.current = true;
    const elapsed = Math.round(performance.now() - startedAt.current);
    const durationMs = Math.min(elapsed, MAX_DURATION_MS);
    reportMeasure(window.location.pathname, (route) => ({
      kind: 'screen_ready',
      route,
      durationMs,
    }));
  }, [pending]);
}
