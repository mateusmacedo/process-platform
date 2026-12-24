import { NOTATION_KEYWORDS } from './block-notation-keywords';
import { kindOf } from './block-specs';
import type { BlockData, BlockKind, GraphNode } from './blocks';
import {
  type Declarations,
  definitionsOf,
  EMPTY_DECLARATIONS,
  type EventDefinitionType,
} from './declarations';
import { uniformType } from './event-types';

/** A forma do símbolo, na notação visual inspirada em BPMN. */
export type NotationShape =
  | 'start-event'
  | 'intermediate-event'
  | 'boundary-event'
  | 'end-event'
  | 'task'
  | 'subprocess'
  | 'call-activity'
  | 'gateway'
  | 'annotation';

/** O sinal dentro da forma, que diz o tipo do evento, da atividade ou do desvio. */
export type NotationMarker =
  | 'none'
  | 'message'
  | 'timer'
  | 'error'
  | 'escalation'
  | 'escalation-throw'
  | 'signal'
  | 'signal-throw'
  | 'multiple'
  | 'multiple-throw'
  | 'user'
  | 'approval'
  | 'service'
  | 'send'
  | 'multi-instance'
  | 'collapsed'
  | 'exclusive'
  | 'inclusive'
  | 'parallel'
  | 'loop';

/**
 * A notação de um bloco: o desenho do símbolo, o nome do elemento em BPMN e os termos de busca, em PT-BR e em inglês,
 * minúsculos.
 *
 * NOTE: `adapted` marca o tipo sem par exato no BPMN, em que o nome é o do elemento mais próximo; `interrupting` só é
 * falso no evento de borda que abre um caminho a mais sem interromper a atividade.
 */
export interface BlockNotation {
  readonly shape: NotationShape;
  readonly marker: NotationMarker;
  readonly bpmnName: string;
  readonly adapted: boolean;
  readonly keywords: readonly string[];
  readonly interrupting: boolean;
}

const EXACT = { adapted: false, interrupting: true } as const;

// NOTE: sem par exato no BPMN, o tipo leva o nome do elemento mais próximo.
const ADAPTED = { adapted: true, interrupting: true } as const;

type NotationDrawing = Omit<BlockNotation, 'keywords'>;

const NOTATION_BY_KIND: Readonly<Record<BlockKind, NotationDrawing>> = {
  start: {
    shape: 'start-event',
    marker: 'none',
    bpmnName: 'Evento de início',
    ...EXACT,
  },
  'wait-event': {
    shape: 'intermediate-event',
    marker: 'message',
    bpmnName: 'Evento intermediário de captura',
    ...EXACT,
  },
  'throw-event': {
    shape: 'intermediate-event',
    marker: 'none',
    bpmnName: 'Evento intermediário de lançamento',
    ...EXACT,
  },
  timer: {
    shape: 'intermediate-event',
    marker: 'timer',
    bpmnName: 'Evento intermediário de timer',
    ...EXACT,
  },
  exception: {
    shape: 'boundary-event',
    marker: 'error',
    bpmnName: 'Evento de borda de erro',
    ...EXACT,
  },
  end: {
    shape: 'end-event',
    marker: 'none',
    bpmnName: 'Evento de fim',
    ...EXACT,
  },
  task: {
    shape: 'task',
    marker: 'none',
    bpmnName: 'Tarefa',
    ...EXACT,
  },
  'human-task': {
    shape: 'task',
    marker: 'user',
    bpmnName: 'Tarefa de usuário',
    ...EXACT,
  },
  approval: {
    shape: 'task',
    marker: 'approval',
    bpmnName: 'Tarefa de usuário',
    ...ADAPTED,
  },
  'automated-task': {
    shape: 'task',
    marker: 'service',
    bpmnName: 'Tarefa de serviço',
    ...EXACT,
  },
  'send-message': {
    shape: 'task',
    marker: 'send',
    bpmnName: 'Tarefa de envio',
    ...EXACT,
  },
  'for-each': {
    shape: 'task',
    marker: 'multi-instance',
    bpmnName: 'Atividade multi-instância',
    ...EXACT,
  },
  subprocess: {
    shape: 'subprocess',
    marker: 'collapsed',
    bpmnName: 'Subprocesso',
    ...EXACT,
  },
  decision: {
    shape: 'gateway',
    marker: 'exclusive',
    bpmnName: 'Gateway exclusivo (divergente)',
    ...EXACT,
  },
  merge: {
    shape: 'gateway',
    marker: 'exclusive',
    bpmnName: 'Gateway exclusivo (convergente)',
    ...EXACT,
  },
  'inclusive-split': {
    shape: 'gateway',
    marker: 'inclusive',
    bpmnName: 'Gateway inclusivo (divergente)',
    ...EXACT,
  },
  'inclusive-join': {
    shape: 'gateway',
    marker: 'inclusive',
    bpmnName: 'Gateway inclusivo (convergente)',
    ...EXACT,
  },
  'parallel-split': {
    shape: 'gateway',
    marker: 'parallel',
    bpmnName: 'Gateway paralelo (divergente)',
    ...EXACT,
  },
  'parallel-join': {
    shape: 'gateway',
    marker: 'parallel',
    bpmnName: 'Gateway paralelo (convergente)',
    ...EXACT,
  },
  loop: {
    shape: 'gateway',
    marker: 'loop',
    bpmnName: 'Atividade em laço',
    ...ADAPTED,
  },
  annotation: {
    shape: 'annotation',
    marker: 'none',
    bpmnName: 'Anotação de texto',
    ...EXACT,
  },
};

/** A notação padrão do tipo, como aparece na biblioteca e no seletor de bloco. */
export function notationOf(kind: BlockKind): BlockNotation {
  return { ...NOTATION_BY_KIND[kind], keywords: NOTATION_KEYWORDS[kind] };
}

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

function subprocessNotation(data: BlockData): BlockNotation {
  const subprocess = notationOf('subprocess');
  if (data.called === undefined) {
    return subprocess;
  }
  return {
    ...subprocess,
    shape: 'call-activity',
    bpmnName: 'Atividade de chamada',
  };
}

/** A notação de um bloco do canvas: a do tipo, ajustada pelo gatilho, pelas definições ou pelo processo chamado. */
export function nodeNotation(
  node: Pick<GraphNode, 'type' | 'data'>,
  declarations: Declarations = EMPTY_DECLARATIONS,
): BlockNotation {
  const kind = kindOf(node);
  if (kind === 'start') {
    return startNotation(node.data);
  }
  if (kind === 'exception') {
    return exceptionNotation(node.data, declarations);
  }
  if (kind === 'subprocess') {
    return subprocessNotation(node.data);
  }
  if (kind === 'end' || kind === 'throw-event') {
    return throwingNotation(node.data, declarations, kind);
  }
  if (kind === 'wait-event') {
    return waitNotation(node.data);
  }
  return notationOf(kind);
}

/** O nome em BPMN para a tela, avisando quando o tipo é só parecido com o elemento. */
export function notationCaption(notation: BlockNotation): string {
  if (notation.adapted) {
    return `Próprio da plataforma; no BPMN, o mais próximo é ${notation.bpmnName}`;
  }
  return `BPMN: ${notation.bpmnName}`;
}
