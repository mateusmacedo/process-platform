import { blockName, kindOf, specOf } from './block-specs';
import {
  type BlockKind,
  type GraphNode,
  type InputLimit,
  OUTPUT_HANDLE,
} from './blocks';
import type { EventTriggerType } from './declarations';
import { uniformType } from './event-types';
import { isRepeated } from './repeated-steps';

/** Id da saída de Aguardar evento quando o evento chega. */
export const RECEIVED_HANDLE = 'received';
/**
 * Id da saída "Prazo expirado": da espera, quando o prazo termina antes do evento, e da tarefa humana e da aprovação,
 * quando o prazo de atendimento termina antes da decisão.
 */
export const EXPIRED_HANDLE = 'expired';
/** Id da saída de Aprovação quando a pessoa aprova. */
export const APPROVED_HANDLE = 'approved';
/** Id da saída de Aprovação quando a pessoa rejeita. */
export const REJECTED_HANDLE = 'rejected';
/** Id da saída do Laço enquanto as passagens não passaram do máximo. */
export const REPEAT_HANDLE = 'next';
/** Id da saída do Laço na chegada depois do máximo de passagens. */
export const EXHAUSTED_HANDLE = 'exhausted';

/** O que a passagem por uma saída significa, para o rótulo da conexão. */
export type TransitionMeaning =
  | 'next'
  | 'condition'
  | 'parallel'
  | 'received'
  | 'expired'
  | 'approved'
  | 'rejected'
  | 'exception'
  | 'repeat'
  | 'exhausted';

export interface OutputPort {
  readonly id: string;
  readonly meaning: TransitionMeaning;
  /** Nome da saída na tela; a saída única de uma atividade não tem nome. */
  readonly label?: string;
}

/** O que as portas de um bloco dependem: o tipo e os dados. */
export type PortNode = Pick<GraphNode, 'type' | 'data'>;

/** Como a tela chama a borda sem definição de evento, que captura qualquer erro. */
export const ANY_ERROR_LABEL = 'Erro técnico';

function branchPorts(node: PortNode): OutputPort[] {
  const meaning: TransitionMeaning =
    kindOf(node) === 'parallel-split' ? 'parallel' : 'condition';
  const ports: OutputPort[] = [];
  for (const branch of node.data.branches ?? []) {
    ports.push({ id: branch.id, meaning, label: branch.label });
  }
  return ports;
}

const RECEIVED_PORT: OutputPort = {
  id: RECEIVED_HANDLE,
  meaning: 'received',
  label: 'Evento recebido',
};

const EXPIRED_PORT: OutputPort = {
  id: EXPIRED_HANDLE,
  meaning: 'expired',
  label: 'Prazo expirado',
};

/** O campo de prazo que, preenchido, abre a saída "Prazo expirado" de cada tipo que a tem. */
const DUE_FIELD: Readonly<Partial<Record<BlockKind, 'deadline' | 'dueIn'>>> = {
  'wait-event': 'deadline',
  'human-task': 'dueIn',
  approval: 'dueIn',
};

/**
 * A saída "Prazo expirado", que só existe com o prazo do tipo preenchido e, na tarefa humana e na aprovação, com a
 * política de vencimento que segue por ela (a ausente vale `expired-path`); vem depois das saídas do modo de saída.
 */
function duePorts(node: PortNode): OutputPort[] {
  const field = DUE_FIELD[kindOf(node)];
  if (field === undefined || node.data[field] === undefined) {
    return [];
  }
  const policy = node.data.onExpiry ?? 'expired-path';
  if (field === 'dueIn' && policy !== 'expired-path') {
    return [];
  }
  return [EXPIRED_PORT];
}

/** As duas saídas fixas da Aprovação; a favorável vem primeiro, e é por ela que segue o bloco inserido numa conexão. */
const VERDICT_PORTS: readonly OutputPort[] = [
  { id: APPROVED_HANDLE, meaning: 'approved', label: 'Aprovado' },
  { id: REJECTED_HANDLE, meaning: 'rejected', label: 'Rejeitado' },
];

/** As duas saídas fixas do Laço; a de repetir vem primeiro, e é por ela que segue o bloco inserido numa conexão. */
const PASS_PORTS: readonly OutputPort[] = [
  { id: REPEAT_HANDLE, meaning: 'repeat', label: 'Repetir' },
  { id: EXHAUSTED_HANDLE, meaning: 'exhausted', label: 'Limite atingido' },
];

function singlePort(node: PortNode): OutputPort {
  if (kindOf(node) !== 'exception') {
    return { id: OUTPUT_HANDLE, meaning: 'next' };
  }
  return {
    id: OUTPUT_HANDLE,
    meaning: 'exception',
    label: exceptionPortLabel(node),
  };
}

const SEVERAL_CAPTURES_LABEL = 'Evento capturado';

const CAPTURE_PORT_LABEL: Readonly<Partial<Record<EventTriggerType, string>>> =
  {
    escalation: 'Escalação',
    signal: 'Sinal',
    message: 'Mensagem',
    timer: 'Tempo esgotado',
  };

/** A referida não diz o tipo aqui, sem as definições do processo: a saída fica genérica. */
function exceptionPortLabel(node: PortNode): string {
  const contained = node.data.eventDefinitions ?? [];
  if ((node.data.eventDefinitionRefs?.length ?? 0) > 0) {
    return SEVERAL_CAPTURES_LABEL;
  }
  if (contained.every((definition) => definition.type === 'error')) {
    return ANY_ERROR_LABEL;
  }
  const type = uniformType(contained);
  const label = type === undefined ? undefined : CAPTURE_PORT_LABEL[type];
  return label ?? SEVERAL_CAPTURES_LABEL;
}

function modePorts(node: PortNode): readonly OutputPort[] {
  const { output } = specOf(kindOf(node));
  if (output === 'single') {
    return [singlePort(node)];
  }
  if (output === 'branches') {
    return branchPorts(node);
  }
  if (output === 'events') {
    return [RECEIVED_PORT];
  }
  if (output === 'verdicts') {
    return VERDICT_PORTS;
  }
  if (output === 'passes') {
    return PASS_PORTS;
  }
  return [];
}

/**
 * Saídas reais do bloco, na ordem da tela: as do modo de saída e, por último, a do prazo expirado, quando há prazo. A
 * etapa que se repete só tem a de seguir, porque cada instância pode ter um desfecho.
 */
export function outputPorts(node: PortNode): readonly OutputPort[] {
  if (isRepeated(node)) {
    return [{ id: OUTPUT_HANDLE, meaning: 'next' }];
  }
  return [...modePorts(node), ...duePorts(node)];
}

/** Ids dos pontos de saída do bloco. */
export function outputHandles(node: PortNode): readonly string[] {
  return outputPorts(node).map((port) => port.id);
}

export interface FindOutputPortParams {
  readonly node: PortNode;
  readonly handle: string;
}

export function findOutputPort(
  params: FindOutputPortParams,
): OutputPort | undefined {
  const { node, handle } = params;
  return outputPorts(node).find((port) => port.id === handle);
}

export function inputLimit(node: PortNode): InputLimit {
  return specOf(kindOf(node)).input;
}

/** Nome acessível do ponto de entrada: "Entrada de X". */
export function inputPortLabel(node: PortNode): string {
  return `Entrada de ${blockName(node)}`;
}

export interface OutputPortLabelParams {
  readonly node: PortNode;
  readonly port: OutputPort;
}

/** Nome acessível de uma saída: "Saída de X", "Ramo Y de X" ou o desfecho da espera, da aprovação ou da borda. */
export function outputPortLabel(params: OutputPortLabelParams): string {
  const { node, port } = params;
  const name = blockName(node);
  if (port.meaning === 'condition' || port.meaning === 'parallel') {
    return `Ramo ${port.label} de ${name}`;
  }
  if (port.label) {
    return `Saída ${port.label} de ${name}`;
  }
  return `Saída de ${name}`;
}

/** Nome do significado da transição, mostrado junto ao rótulo da conexão. */
export const TRANSITION_TEXT: Readonly<Record<TransitionMeaning, string>> = {
  next: 'Sequência',
  condition: 'Condição',
  parallel: 'Ramo paralelo',
  received: 'Evento recebido',
  expired: 'Expiração',
  approved: 'Aprovação',
  rejected: 'Rejeição',
  exception: 'Evento de borda',
  repeat: 'Repetição',
  exhausted: 'Limite do laço',
};
