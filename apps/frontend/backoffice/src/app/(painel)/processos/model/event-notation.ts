import {
  type BlockNotation,
  type NotationMarker,
  notationOf,
} from './block-notation';
import type { BlockData, BlockKind } from './blocks';
import {
  type Declarations,
  definitionsOf,
  type EventDefinitionType,
} from './declarations';
import { uniformType } from './event-types';

function startNotation(data: BlockData): BlockNotation {
  const start = notationOf('start');
  if (data.trigger === 'message') {
    return {
      ...start,
      marker: 'message',
      bpmnName: 'Evento de início por mensagem',
    };
  }
  if (data.trigger === 'schedule') {
    return {
      ...start,
      marker: 'timer',
      bpmnName: 'Evento de início por timer',
    };
  }
  return start;
}

interface TypedNotation {
  readonly marker: NotationMarker;
  readonly bpmnName: string;
}

const BOUNDARY_BY_TYPE: Readonly<Record<EventDefinitionType, TypedNotation>> = {
  error: { marker: 'error', bpmnName: 'Evento de borda de erro' },
  escalation: {
    marker: 'escalation',
    bpmnName: 'Evento de borda de escalação',
  },
  signal: { marker: 'signal', bpmnName: 'Evento de borda de sinal' },
};

const END_BY_TYPE: Readonly<Record<EventDefinitionType, TypedNotation>> = {
  error: { marker: 'error', bpmnName: 'Evento de fim de erro' },
  escalation: {
    marker: 'escalation-throw',
    bpmnName: 'Evento de fim de escalação',
  },
  signal: { marker: 'signal-throw', bpmnName: 'Evento de fim de sinal' },
};

const THROW_BY_TYPE: Readonly<Record<EventDefinitionType, TypedNotation>> = {
  error: {
    marker: 'none',
    bpmnName: 'Evento intermediário de lançamento',
  },
  escalation: {
    marker: 'escalation-throw',
    bpmnName: 'Evento intermediário de lançamento de escalação',
  },
  signal: {
    marker: 'signal-throw',
    bpmnName: 'Evento intermediário de lançamento de sinal',
  },
};

interface DefinedEvent {
  readonly count: number;
  /** O tipo único das definições; a referência que o processo não declara não conta. */
  readonly type: EventDefinitionType | undefined;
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

// WHY: no BPMN 2.0 o evento de borda de erro sempre interrompe a atividade; o erro que abre um caminho a mais sem
// interromper é próprio da plataforma, e a notação o marca como adaptação. Escalação e sinal aceitam as duas formas.
function exceptionNotation(
  data: BlockData,
  declarations: Declarations,
): BlockNotation {
  const exception = notationOf('exception');
  const interrupting = data.interrupting !== false;
  if (data.exceptionTrigger === 'timeout') {
    return {
      ...exception,
      marker: 'timer',
      bpmnName: 'Evento de borda de timer',
      interrupting,
    };
  }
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

// NOTE: no BPMN, o evento com mais de uma definição lança todas e leva o pentágono cheio no lugar do marcador.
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

// NOTE: a espera sem definição é o evento de captura de mensagem; com sinal, o de captura de sinal.
function waitNotation(data: BlockData): BlockNotation {
  const wait = notationOf('wait-event');
  const count =
    (data.eventDefinitions?.length ?? 0) +
    (data.eventDefinitionRefs?.length ?? 0);
  if (count === 0) {
    return wait;
  }
  return count === 1
    ? {
        ...wait,
        marker: 'signal',
        bpmnName: 'Evento intermediário de captura de sinal',
      }
    : {
        ...wait,
        marker: 'multiple',
        bpmnName: 'Evento intermediário de captura múltiplo',
      };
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
    return startNotation(data);
  }
  if (kind === 'exception') {
    return exceptionNotation(data, declarations);
  }
  if (kind === 'end' || kind === 'throw-event') {
    return throwingNotation(data, declarations, kind);
  }
  if (kind === 'wait-event') {
    return waitNotation(data);
  }
  return notationOf(kind);
}
