'use client';

import { useReportWebVitals } from 'next/web-vitals';

import type { WebVitalName } from '@/shared/api/client-event-types';
import { MAX_DURATION_MS, reportMeasure } from '@/shared/api/client-events';

/** O maior valor que o contrato aceita por medida: o CLS é uma nota sem unidade, e as outras são durações. */
const HIGHEST_VALUE: Record<WebVitalName, number> = {
  LCP: MAX_DURATION_MS,
  INP: MAX_DURATION_MS,
  CLS: 10,
};

/**
 * WHY: o navegador mede o documento, e não cada navegação interna; as três medidas ficam na rota em que ele abriu, e o
 * tempo das navegações internas vai em `screen_ready`.
 */
const documentPath =
  typeof window === 'undefined' ? '/' : window.location.pathname;

interface Metric {
  readonly name: string;
  readonly value: number;
}

function isReported(name: string): name is WebVitalName {
  return Object.hasOwn(HIGHEST_VALUE, name);
}

function reportVital({ name, value }: Metric): void {
  if (!isReported(name)) {
    return;
  }
  reportMeasure(documentPath, (route) => ({
    kind: 'web_vital',
    route,
    name,
    value: Math.min(value, HIGHEST_VALUE[name]),
  }));
}

/** Relata ao BFF o que o navegador mede do carregamento e da resposta da página. Não desenha nada. */
export function WebVitalsReporter() {
  useReportWebVitals(reportVital);
  return null;
}
