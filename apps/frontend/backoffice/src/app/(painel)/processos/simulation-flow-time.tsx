import type { OpenStep } from '@/shared/api/process-simulation-contract';

import { flowTimerText } from './model/timer-definition';

/**
 * WHY: o temporizador e a espera por um evento nunca são de uma pessoa. Quando o serviço os entrega a uma, o tempo da
 * espera não pôde ser calculado.
 */
const TIMED_KINDS: ReadonlySet<string> = new Set(['timer', 'wait-event']);

const NOT_CALCULATED =
  'Não deu para calcular o tempo desta espera, e a etapa ficou com uma pessoa. Conclua para seguir.';

export interface FlowTimeNoteProps {
  readonly open: OpenStep;
}

/** O tempo que a etapa aberta espera, já calculado, ou o aviso de que ele não pôde ser calculado. */
export function FlowTimeNote({ open }: Readonly<FlowTimeNoteProps>) {
  if (open.waiting === 'person' && TIMED_KINDS.has(open.kind)) {
    return <p className="small text-warning-emphasis mb-0">{NOT_CALCULATED}</p>;
  }
  const { timer } = open.times;
  const text = timer === undefined ? '' : flowTimerText(timer);
  return text === '' ? null : (
    <p className="small text-body-secondary mb-0">{`${text}.`}</p>
  );
}
