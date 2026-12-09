import type { ProcessDocumentPayload } from '@/shared/api/process-contract';
import type { ProcessPlan } from '@/shared/process/plan';

import { parseDocument } from './model/draft';
import { compilePlan } from './model/plan-compile';

/**
 * O roteiro que o motor do navegador segue, compilado do desenho da versão publicada; `null` quando o desenho não é
 * legível. WHY: o serviço guarda só o grafo; o roteiro sai daqui, no navegador, até o motor passar para o serviço.
 */
export function planOfDocument(
  document: ProcessDocumentPayload,
): ProcessPlan | null {
  const reading = parseDocument(JSON.stringify(document));
  return reading === null ? null : compilePlan(reading.document);
}
