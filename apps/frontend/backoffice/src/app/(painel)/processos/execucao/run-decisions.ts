/**
 * O fato de etapa resolvida, com o evento de borda que a pessoa acionou.
 *
 * WHY: o fato traz esse evento só como uma saída, com o id; o nome dele vem do desenho da versão.
 */
import type { TimelineEntry } from '@/shared/api/run-contract';
import { exitKey, type RunEvent } from '@/shared/process/step-marks';
import { isFilledText } from '@/shared/process/stored-values';
import { timelineText } from '@/shared/process/timeline-text';

import type { BoundaryNames } from '../viewer/document-boundaries';
import { type EventRecord, recordOnBoundary } from './run-event-records';

const DECIDED = 'run.step-decided.v1';

function textOf(value: unknown): string {
  return isFilledText(value) ? value : '';
}

export function isDecision(entry: TimelineEntry): boolean {
  return entry.type === DECIDED;
}

/** Os ids das saídas por onde a etapa resolvida seguiu. */
export function exitsOf(entry: TimelineEntry): readonly string[] {
  const exits = entry.body.exits;
  return Array.isArray(exits) ? exits.filter(isFilledText) : [];
}

export interface DecisionParams {
  readonly entry: TimelineEntry;
  readonly boundaries: BoundaryNames;
}

interface RaisedBoundary {
  readonly id: string;
  readonly name: string;
}

function raisedBoundary({
  entry,
  boundaries,
}: DecisionParams): RaisedBoundary | undefined {
  const stepRef = textOf(entry.body.step);
  for (const exitId of exitsOf(entry)) {
    const name = boundaries.get(exitKey({ stepRef, exitId }));
    if (name !== undefined) {
      return { id: exitId, name };
    }
  }
  return undefined;
}

/** Os registros da etapa resolvida no painel do diagrama: o dela e o do evento de borda acionado. */
export function decisionRecords(
  params: DecisionParams,
): readonly EventRecord[] {
  const { entry } = params;
  const stepRef = textOf(entry.body.step);
  const label = textOf(entry.body.stepName);
  const step = { at: entry.occurredAt, stepRef, label };
  const name = label || stepRef;
  const raised = raisedBoundary(params);
  if (raised === undefined) {
    const kind = exitsOf(entry).length > 1 ? 'choice' : 'step';
    return [{ stepRef, name, event: { ...step, kind } }];
  }
  const event: RunEvent = { ...step, kind: 'event', detail: raised.name };
  return [
    { stepRef, name, event },
    recordOnBoundary({
      event,
      stepRef,
      exception: raised.id,
      name: raised.name,
    }),
  ];
}

/** O fato na linha do tempo da tela que tem o desenho: diz qual evento de borda a pessoa acionou. */
export function runTimelineText(params: DecisionParams): string {
  const { entry } = params;
  const raised = isDecision(entry) ? raisedBoundary(params) : undefined;
  if (raised === undefined) {
    return timelineText(entry);
  }
  const step = textOf(entry.body.stepName) || textOf(entry.body.step);
  return `Borda "${raised.name}" acionada por uma pessoa na etapa "${step}", interrompendo a atividade`;
}
