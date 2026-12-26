/**
 * O que a linha do tempo só diz com dois fatos juntos: a etapa que o tempo venceu e a etapa que um Fim com término
 * encerrou.
 *
 * WHY: o fato da retirada e o da etapa resolvida trazem a ativação; é o fato que a abriu que diz qual etapa era e que ela
 * esperava um tempo.
 */
import type { TimelineEntry } from '@/shared/api/run-contract';
import { isFilledText } from '@/shared/process/stored-values';

import type { EventRecord } from './run-event-records';

const TIMER_STARTED = 'run.timer-started.v1';
const TERMINATED = 'terminated';

function textOf(value: unknown): string {
  return isFilledText(value) ? value : '';
}

/** As ativações que esperam ou esperaram um tempo do fluxo. */
export function timedActivations(
  timeline: readonly TimelineEntry[],
): ReadonlySet<string> {
  const timed = new Set<string>();
  for (const entry of timeline) {
    const activation = textOf(entry.body.activationId);
    if (entry.type === TIMER_STARTED && activation !== '') {
      timed.add(activation);
    }
  }
  return timed;
}

interface OpenedStep {
  readonly stepRef: string;
  readonly name: string;
}

function openedSteps(
  timeline: readonly TimelineEntry[],
): ReadonlyMap<string, OpenedStep> {
  const opened = new Map<string, OpenedStep>();
  for (const { body } of timeline) {
    const activation = textOf(body.activationId);
    const stepRef = textOf(body.step);
    if (activation !== '' && stepRef !== '') {
      opened.set(activation, {
        stepRef,
        name: textOf(body.stepName) || stepRef,
      });
    }
  }
  return opened;
}

/**
 * O registro de cada etapa que um Fim com término encerrou, um por ativação, pelo fato que o trouxe; a etapa que se
 * abriu antes da parte carregada da linha do tempo fica de fora.
 */
export function terminatedSteps(
  timeline: readonly TimelineEntry[],
): ReadonlyMap<TimelineEntry, EventRecord> {
  const opened = openedSteps(timeline);
  const seen = new Set<string>();
  const records = new Map<TimelineEntry, EventRecord>();
  for (const entry of timeline) {
    const activation = textOf(entry.body.activationId);
    const step = opened.get(activation);
    if (
      entry.body.reason !== TERMINATED ||
      step === undefined ||
      seen.has(activation)
    ) {
      continue;
    }
    seen.add(activation);
    const { stepRef, name } = step;
    records.set(entry, {
      stepRef,
      name,
      event: { at: entry.occurredAt, kind: 'withdrawn', stepRef, label: name },
    });
  }
  return records;
}
