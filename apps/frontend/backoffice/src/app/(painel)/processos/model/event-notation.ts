import {
  type BlockNotation,
  type NotationMarker,
  notationOf,
} from './block-notation';
import type { BlockData, BlockKind, StartTrigger } from './blocks';
import {
  type Declarations,
  definitionsOf,
  type EventTriggerType,
} from './declarations';
import { uniformType } from './event-types';

interface TypedNotation {
  readonly marker: NotationMarker;
  readonly bpmnName: string;
}

/** A notação de cada tipo que o bloco aceita; no que ele não aceita, vale a do bloco. */
type NotationByType = Readonly<
  Partial<Record<EventTriggerType, TypedNotation>>
>;

const BOUNDARY_BY_TYPE: NotationByType = {
  error: { marker: 'error', bpmnName: 'Evento de borda de erro' },
  escalation: {
    marker: 'escalation',
    bpmnName: 'Evento de borda de escalação',
  },
  signal: { marker: 'signal', bpmnName: 'Evento de borda de sinal' },
  message: { marker: 'message', bpmnName: 'Evento de borda de mensagem' },
  timer: { marker: 'timer', bpmnName: 'Evento de borda de timer' },
};

const END_BY_TYPE: NotationByType = {
  error: { marker: 'error-throw', bpmnName: 'Evento de fim de erro' },
  escalation: {
    marker: 'escalation-throw',
    bpmnName: 'Evento de fim de escalação',
  },
  signal: { marker: 'signal-throw', bpmnName: 'Evento de fim de sinal' },
  message: { marker: 'message-throw', bpmnName: 'Evento de fim de mensagem' },
  terminate: { marker: 'terminate', bpmnName: 'Evento de fim de término' },
};

const THROW_BY_TYPE: NotationByType = {
  escalation: {
    marker: 'escalation-throw',
    bpmnName: 'Evento intermediário de lançamento de escalação',
  },
  signal: {
    marker: 'signal-throw',
    bpmnName: 'Evento intermediário de lançamento de sinal',
  },
  message: {
    marker: 'message-throw',
    bpmnName: 'Evento intermediário de lançamento de mensagem',
  },
};

const CATCH_BY_TYPE: NotationByType = {
  message: {
    marker: 'message',
    bpmnName: 'Evento intermediário de captura de mensagem',
  },
  signal: {
    marker: 'signal',
    bpmnName: 'Evento intermediário de captura de sinal',
  },
  timer: {
    marker: 'timer',
    bpmnName: 'Evento intermediário de captura de timer',
  },
};

interface DefinedEvent {
  readonly count: number;
  /** O tipo único das definições; a referência que o processo não declara não conta. */
  readonly type: EventTriggerType | undefined;
}

function definedEvent(
  data: BlockData,
  declarations: Declarations,
): DefinedEvent {
  const count =
    (data.eventDefinitions?.length ?? 0) +
    (data.eventDefinitionRefs?.length ?? 0);
  return { count, type: uniformType(definitionsOf(data, declarations)) };
}

const START_BY_TYPE: NotationByType = {
  message: { marker: 'message', bpmnName: 'Evento de início por mensagem' },
  signal: { marker: 'signal', bpmnName: 'Evento de início por sinal' },
  timer: { marker: 'timer', bpmnName: 'Evento de início por timer' },
};

/** O gatilho que o formato antigo desenha; ele não começa o processo sozinho, e o cartão do bloco diz isso. */
const OLD_START_TYPE: Readonly<
  Partial<Record<StartTrigger, EventTriggerType>>
> = { message: 'message', schedule: 'timer' };

function startNotation(
  data: BlockData,
  declarations: Declarations,
): BlockNotation {
  const start = notationOf('start');
  const { count, type } = definedEvent(data, declarations);
  if (count > 1) {
    return {
      ...start,
      marker: 'multiple',
      bpmnName: 'Evento de início múltiplo',
    };
  }
  const drawn = type ?? OLD_START_TYPE[data.trigger ?? 'manual'];
  return drawn === undefined ? start : { ...start, ...START_BY_TYPE[drawn] };
}

// WHY: no BPMN 2.0 o evento de borda de erro sempre interrompe a atividade; o erro que abre um caminho a mais sem
// interromper é próprio da plataforma, e a notação o marca como adaptação. Escalação, sinal e mensagem aceitam as duas
// formas.
function exceptionNotation(
  data: BlockData,
  declarations: Declarations,
): BlockNotation {
  const exception = notationOf('exception');
  const interrupting = data.interrupting !== false;
  const { count, type = 'error' } = definedEvent(data, declarations);
  if (count > 1) {
    return {
      ...exception,
      marker: 'multiple',
      bpmnName: 'Evento de borda múltiplo',
      interrupting,
    };
  }
  return {
    ...exception,
    ...BOUNDARY_BY_TYPE[type],
    interrupting,
    adapted: type === 'error' && !interrupting,
  };
}

// NOTE: no BPMN, o evento com mais de uma definição lança todas e leva o pentágono cheio no lugar do marcador; o tempo só
// se captura, e o término só existe no fim.
function throwingNotation(
  data: BlockData,
  declarations: Declarations,
  kind: 'end' | 'throw-event',
): BlockNotation {
  const base = notationOf(kind);
  const { count, type = 'error' } = definedEvent(data, declarations);
  if (count === 0) {
    return base;
  }
  if (count === 1) {
    const byType = kind === 'end' ? END_BY_TYPE : THROW_BY_TYPE;
    return { ...base, ...byType[type] };
  }
  return {
    ...base,
    marker: 'multiple-throw',
    bpmnName:
      kind === 'end'
        ? 'Evento de fim múltiplo'
        : 'Evento intermediário de lançamento múltiplo',
  };
}

// NOTE: a espera sem definição é o evento de captura, com o envelope; com uma definição, vale o tipo dela. O prazo da
// espera não existe no evento do BPMN, e a notação marca a espera que o tem como adaptação.
function waitNotation(
  data: BlockData,
  declarations: Declarations,
): BlockNotation {
  const wait = {
    ...notationOf('wait-event'),
    adapted: data.deadline !== undefined,
  };
  const { count, type = 'signal' } = definedEvent(data, declarations);
  if (count === 0) {
    return wait;
  }
  if (count > 1) {
    return {
      ...wait,
      marker: 'multiple',
      bpmnName: 'Evento intermediário de captura múltiplo',
    };
  }
  return { ...wait, ...CATCH_BY_TYPE[type] };
}

export interface EventNotationParams {
  readonly kind: BlockKind;
  readonly data: BlockData;
  readonly declarations: Declarations;
}

/** A notação do evento pelo gatilho e pelas definições dele; nos demais blocos, a do tipo. */
export function eventNotation({
  kind,
  data,
  declarations,
}: EventNotationParams): BlockNotation {
  if (kind === 'start') {
    return startNotation(data, declarations);
  }
  if (kind === 'exception') {
    return exceptionNotation(data, declarations);
  }
  if (kind === 'end' || kind === 'throw-event') {
    return throwingNotation(data, declarations, kind);
  }
  if (kind === 'wait-event') {
    return waitNotation(data, declarations);
  }
  return notationOf(kind);
}
