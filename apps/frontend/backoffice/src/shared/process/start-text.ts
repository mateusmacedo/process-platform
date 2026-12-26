/** O que começou um processo, em palavras: as mesmas na simulação, na linha do tempo, na situação e no vínculo. */

/** O evento que começa um processo sozinho. */
export type StartEventKind = 'timer' | 'signal' | 'message';

const EVENT_NOUN: Readonly<Record<StartEventKind, string>> = {
  timer: 'Tempo',
  signal: 'Sinal',
  message: 'Mensagem',
};

const EVENT_CAUSE: Readonly<Record<StartEventKind, string>> = {
  timer: 'pelo tempo',
  signal: 'pelo sinal',
  message: 'pela mensagem',
};

export function isStartEventKind(value: unknown): value is StartEventKind {
  return typeof value === 'string' && Object.hasOwn(EVENT_NOUN, value);
}

export interface StartEventFacts {
  readonly kind: StartEventKind;
  /** O nome da mensagem ou do sinal; o tempo não tem. */
  readonly eventName?: string;
}

function named(text: string, name: string | undefined): string {
  return name === undefined ? text : `${text} ${name}`;
}

/** "Mensagem pedido.recebido", "Sinal pedido-pago" ou "Tempo". */
export function startEventText({ kind, eventName }: StartEventFacts): string {
  return named(EVENT_NOUN[kind], eventName);
}

/** "pela mensagem pedido.recebido", "pelo sinal pedido-pago" ou "pelo tempo". */
export function startCause({ kind, eventName }: StartEventFacts): string {
  return named(EVENT_CAUSE[kind], eventName);
}

export interface StartFacts {
  /** O nome do Início por onde começou. */
  readonly startName?: string;
  /** Ausente quando uma pessoa, a coluna ou uma chamada começou o processo. */
  readonly event?: StartEventFacts;
}

/** O complemento de "iniciado" ou "iniciada": " pela mensagem pedido.recebido, no Início Pedido chegou". */
export function startedBy({ startName, event }: StartFacts): string {
  const cause = event === undefined ? '' : ` ${startCause(event)}`;
  if (startName === undefined) {
    return cause;
  }
  const comma = cause === '' ? '' : ',';
  return `${cause}${comma} no Início "${startName}"`;
}
