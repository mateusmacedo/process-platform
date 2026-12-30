'use client';

import { useScreenReady } from '@/shared/hooks/use-screen-ready';

/** Para a tela sem dado a esperar, desenhada no servidor: ela está pronta assim que monta. */
export function ScreenReady() {
  useScreenReady(false);
  return null;
}
