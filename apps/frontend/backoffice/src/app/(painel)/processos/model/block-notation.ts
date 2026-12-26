import { NOTATION_KEYWORDS } from './block-notation-keywords';
import type { BlockKind } from './blocks';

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
  | 'annotation'
  | 'data-object';

/** O sinal dentro da forma, que diz o tipo do evento, da atividade ou do desvio. */
export type NotationMarker =
  | 'none'
  | 'message'
  | 'message-throw'
  | 'timer'
  | 'error'
  | 'error-throw'
  | 'escalation'
  | 'escalation-throw'
  | 'signal'
  | 'signal-throw'
  | 'multiple'
  | 'multiple-throw'
  | 'terminate'
  | 'user'
  | 'approval'
  | 'service'
  | 'script'
  | 'send'
  | 'receive'
  | 'multi-instance'
  | 'collapsed'
  | 'exclusive'
  | 'inclusive'
  | 'parallel'
  | 'event-based'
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
  'script-task': {
    shape: 'task',
    marker: 'script',
    bpmnName: 'Tarefa de script',
    ...EXACT,
  },
  'send-message': {
    shape: 'task',
    marker: 'send',
    bpmnName: 'Tarefa de envio',
    ...EXACT,
  },
  'receive-task': {
    shape: 'task',
    marker: 'receive',
    bpmnName: 'Tarefa de recebimento',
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
  'event-gateway': {
    shape: 'gateway',
    marker: 'event-based',
    bpmnName: 'Gateway baseado em eventos',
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
  'data-object': {
    shape: 'data-object',
    marker: 'none',
    bpmnName: 'Objeto de dados',
    ...EXACT,
  },
};

/** A notação padrão do tipo, como aparece na biblioteca e no seletor de bloco. */
export function notationOf(kind: BlockKind): BlockNotation {
  return { ...NOTATION_BY_KIND[kind], keywords: NOTATION_KEYWORDS[kind] };
}

/** O nome em BPMN para a tela, avisando quando o tipo é só parecido com o elemento. */
export function notationCaption(notation: BlockNotation): string {
  if (notation.adapted) {
    return `Próprio da plataforma; no BPMN, o mais próximo é ${notation.bpmnName}`;
  }
  return `BPMN: ${notation.bpmnName}`;
}
