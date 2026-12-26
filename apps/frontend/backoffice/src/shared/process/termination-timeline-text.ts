/** O término na linha do tempo da execução: o nível que o Fim encerrou, o que saiu e o encerramento do processo. */
import type { TimelineEntry } from '@/shared/api/run-contract';

import { isFilledText, isRecord } from './stored-values';
import {
  type TerminationCounts,
  terminationDetails,
  terminationText,
} from './termination-text';

function textOf(value: unknown): string {
  return isFilledText(value) ? value : '';
}

function countOf(value: unknown): number {
  return typeof value === 'number' ? value : 0;
}

function countsOf(body: TimelineEntry['body']): TerminationCounts {
  return {
    steps: countOf(body.cancelledSteps),
    items: countOf(body.cancelledItems),
    activities: countOf(body.cancelledActivities),
    arrivals: countOf(body.droppedArrivals),
  };
}

function scopeOf(body: TimelineEntry['body']): string | undefined {
  return textOf(body.scopeName) || textOf(body.scope) || undefined;
}

/** O que o término encerrou no nível dele, para o painel da etapa. */
export function terminatedScopeDetail(entry: TimelineEntry): string {
  return terminationDetails(countsOf(entry.body)).join(' ');
}

export function scopeTerminatedText(entry: TimelineEntry): string {
  const { stepName, step } = entry.body;
  const end = textOf(stepName) || textOf(step) || 'Fim';
  const text = terminationText({ end, scope: scopeOf(entry.body) });
  return `${text} ${terminatedScopeDetail(entry)}`;
}

/** O Fim com término que o fato cita, "pelo Fim com término "Pedido recusado""; `null` no fato sem término. */
export function terminationCause(entry: TimelineEntry): string | null {
  const { termination } = entry.body;
  if (!isRecord(termination)) {
    return null;
  }
  const end = textOf(termination.name) || textOf(termination.step);
  return end === ''
    ? 'por um Fim com término'
    : `pelo Fim com término "${end}"`;
}
