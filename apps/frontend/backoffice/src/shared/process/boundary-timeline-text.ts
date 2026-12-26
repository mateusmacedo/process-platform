/**
 * Os eventos de borda na linha do tempo da execução: o disparo pelo tempo, a atividade que o evento cancelou e o que
 * toda captura diz da borda que a fez.
 */
import type { TimelineEntry } from '@/shared/api/run-contract';

import {
  cancelledItemsText,
  occurrenceText,
  triggerCause,
} from './boundary-text';
import { formatMoment } from './process-moment';
import { isFilledText } from './stored-values';
import { terminationCause } from './termination-timeline-text';

function textOf(value: unknown): string {
  return isFilledText(value) ? value : '';
}

function numberOf(value: unknown): number | null {
  return typeof value === 'number' ? value : null;
}

function stepOf(entry: TimelineEntry): string {
  const { stepName, step } = entry.body;
  return textOf(stepName) || textOf(step) || 'sem nome';
}

function boundaryOf(entry: TimelineEntry): string {
  return textOf(entry.body.exceptionName) || 'sem nome';
}

/** O fim da frase da captura que sempre interrompe a atividade, como a do erro. */
export const INTERRUPTED = ', interrompendo a atividade';

/** O fim da frase sobre a atividade; vazio no registro que não diz se ela foi interrompida. */
function interruption(entry: TimelineEntry): string {
  const { interrupting } = entry.body;
  if (typeof interrupting !== 'boolean') {
    return '';
  }
  return interrupting ? INTERRUPTED : ', sem interromper a atividade';
}

export interface CapturedByParams {
  readonly entry: TimelineEntry;
  /** O que a borda sem código aceita, "qualquer erro"; sem ele, a captura não tem código. */
  readonly accepts?: string;
}

/** Quem capturou e onde: `pela borda "Recusa" na etapa "Cobrar", sem interromper a atividade`. */
export function capturedBy({ entry, accepts }: CapturedByParams): string {
  const reach =
    entry.body.anyCode === true && accepts !== undefined
      ? `, que aceita ${accepts},`
      : '';
  return `pela borda "${boundaryOf(entry)}"${reach} na etapa "${stepOf(entry)}"${interruption(entry)}`;
}

function momentOf(value: unknown): string {
  return typeof value === 'string' ? formatMoment(value) : '';
}

/**
 * O previsto e, quando o disparo saiu em outro minuto, o instante real.
 *
 * WHY: o registro de uma execução pausada só é gravado na retomada, então a hora dele não é a do disparo.
 */
function clockFacts(entry: TimelineEntry): readonly (string | null)[] {
  const due = momentOf(entry.body.dueAt);
  const fired = momentOf(entry.body.firedAt);
  return [
    due === '' ? null : `previsto para ${due}`,
    fired === '' || fired === due ? null : `disparou em ${fired}`,
  ];
}

/** Os números do disparo: o instante previsto, o real e a ocorrência da repetição. */
export function firingFacts(entry: TimelineEntry): readonly string[] {
  const occurrence = numberOf(entry.body.occurrence);
  return [...clockFacts(entry), occurrenceText({ occurrence })].filter(
    (fact) => fact !== null,
  );
}

export function boundaryTriggeredText(entry: TimelineEntry): string {
  const cause = triggerCause(textOf(entry.body.trigger));
  const by = cause === null ? '' : ` ${cause}`;
  const facts = firingFacts(entry);
  const numbers = facts.length === 0 ? '' : ` (${facts.join(', ')})`;
  const items = cancelledItemsText(numberOf(entry.body.cancelledItems) ?? 0);
  const text = `Borda "${boundaryOf(entry)}" disparada${by} na etapa "${stepOf(entry)}"${interruption(entry)}${numbers}`;
  return items === null ? text : `${text}. ${items}`;
}

/** NOTE: o registro antigo não traz o gatilho, e nele só a mensagem cancelava a atividade. */
function cancellationCause(entry: TimelineEntry): string {
  const terminated = terminationCause(entry);
  if (terminated !== null) {
    return terminated;
  }
  const message = textOf(entry.body.messageName);
  if (message !== '') {
    return `pela mensagem "${message}"`;
  }
  const trigger = textOf(entry.body.trigger);
  return triggerCause(trigger === '' ? 'message' : trigger) ?? 'pelo processo';
}

/** NOTE: o cancelamento não desfaz o que a atividade já fez, e quem lê a linha do tempo precisa saber disso. */
export function activityCancelledText(entry: TimelineEntry): string {
  const title = textOf(entry.body.activityTitle);
  const activity = title === '' ? 'Atividade' : `Atividade "${title}"`;
  const boundary = textOf(entry.body.exceptionName);
  const place = boundary === '' ? '' : `, na borda "${boundary}"`;
  return `${activity} da etapa "${stepOf(entry)}" cancelada ${cancellationCause(entry)}${place}: o efeito dela pode ter ocorrido`;
}
