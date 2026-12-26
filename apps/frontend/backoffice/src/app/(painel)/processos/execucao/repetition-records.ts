/** Os fatos da etapa que se repete como registros dela no painel do diagrama. */
import type { TimelineEntry } from '@/shared/api/run-contract';
import { repetitionFactText } from '@/shared/process/repetition-timeline-text';
import type { RunEvent } from '@/shared/process/step-marks';
import { optionalText } from '@/shared/process/stored-values';

export interface RepetitionRecord {
  readonly stepRef: string;
  readonly name: string;
  readonly event: RunEvent;
}

/** O registro do começo, do fim ou do problema da condição; outro fato, e o fato sem etapa, não dão nenhum. */
export function repetitionRecords(
  entry: TimelineEntry,
): readonly RepetitionRecord[] {
  const stepRef = optionalText(entry.body.step);
  const detail = repetitionFactText(entry);
  if (stepRef === undefined || detail === undefined) {
    return [];
  }
  const name = optionalText(entry.body.stepName) ?? stepRef;
  const event: RunEvent = {
    at: entry.occurredAt,
    kind: 'repetition',
    label: name,
    stepRef,
    detail,
  };
  return [{ stepRef, name, event }];
}
