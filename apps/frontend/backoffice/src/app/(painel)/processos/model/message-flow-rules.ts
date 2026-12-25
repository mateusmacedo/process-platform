/**
 * As regras de conexão do fluxo de mensagem (BPMN 7.5.2): ele liga dois participantes diferentes, e o elemento de cada
 * ponta pode ficar do lado dela. De que lado cada tipo fica (Table 7.4) quem diz é o catálogo de nós do `process`; o
 * painel usa as regras para oferecer só o que vale e dizer por que o resto não entra, e quem recusa é o serviço.
 */
import type { MessageFlowSide, NodeType } from '@/shared/api/process-contract';

import { blockName, kindOf, specOf } from './block-specs';
import type { Graph } from './blocks';
import type {
  Collaboration,
  FlowEndMember,
  MessageFlowEnd,
  Participant,
} from './collaboration';

/** De que lado de um fluxo de mensagem cada tipo de nó pode ficar. */
export type MessageFlowSides = ReadonlyMap<string, MessageFlowSide>;

export function sidesOfNodeTypes(types: readonly NodeType[]): MessageFlowSides {
  return new Map(
    types.map((type) => [type.kind, type.messageFlowSide ?? 'none']),
  );
}

export const END_TEXTS: Readonly<Record<FlowEndMember, string>> = {
  sourceRef: 'origem',
  targetRef: 'destino',
};

/** A outra ponta do fluxo. */
export const OPPOSITE_END: Readonly<Record<FlowEndMember, FlowEndMember>> = {
  sourceRef: 'targetRef',
  targetRef: 'sourceRef',
};

const ALLOWED_SIDES: Readonly<
  Record<FlowEndMember, ReadonlySet<MessageFlowSide>>
> = {
  sourceRef: new Set<MessageFlowSide>(['source', 'both']),
  targetRef: new Set<MessageFlowSide>(['target', 'both']),
};

const WRONG_SIDE: Readonly<Record<FlowEndMember, string>> = {
  sourceRef: 'só pode ser o destino de um fluxo de mensagem',
  targetRef: 'só pode ser a origem de um fluxo de mensagem',
};

const NOT_CONNECTABLE =
  'só participante, atividade e evento de mensagem se ligam a fluxo de mensagem';

export interface KindAtEnd {
  readonly sides: MessageFlowSides;
  /** O tipo do nó; ausente quando a ponta é a borda do participante, que pode ficar dos dois lados. */
  readonly kind: string | undefined;
  readonly member: FlowEndMember;
}

/** Por que o tipo não pode ficar nessa ponta, em PT-BR; `undefined` quando pode. */
export function refusalOfKind({
  sides,
  kind,
  member,
}: KindAtEnd): string | undefined {
  if (kind === undefined) {
    return undefined;
  }
  const side = sides.get(kind) ?? 'none';
  if (side === 'none') {
    return NOT_CONNECTABLE;
  }
  return ALLOWED_SIDES[member].has(side) ? undefined : WRONG_SIDE[member];
}

/** Um elemento do processo do participante, em qualquer nível de subprocesso. */
export interface FlowElement {
  /** O endereço dele, com `/` entre os níveis, como o `process` o guarda na ponta. */
  readonly ref: string;
  /** O nome, precedido pelos dos subprocessos até ele, e o tipo: "Receber › Conferir (Etapa)". */
  readonly name: string;
  readonly kind: string;
}

interface LevelParams {
  readonly graph: Graph;
  readonly refPrefix: string;
  readonly namePrefix: string;
}

function elementsAt({
  graph,
  refPrefix,
  namePrefix,
}: LevelParams): FlowElement[] {
  const elements: FlowElement[] = [];
  for (const node of graph.nodes) {
    const kind = kindOf(node);
    const ref = `${refPrefix}${node.id}`;
    const name = `${namePrefix}${blockName(node)}`;
    elements.push({ ref, name: `${name} (${specOf(kind).label})`, kind });
    if (node.data.process !== undefined) {
      elements.push(
        ...elementsAt({
          graph: node.data.process,
          refPrefix: `${ref}/`,
          namePrefix: `${name} › `,
        }),
      );
    }
  }
  return elements;
}

/** Os elementos do desenho, com os de dentro de um subprocesso logo depois dele. */
export function elementsOf(graph: Graph): readonly FlowElement[] {
  return elementsAt({ graph, refPrefix: '', namePrefix: '' });
}

export interface RefusedElement extends FlowElement {
  readonly reason: string;
}

/** O que pode ficar numa ponta e o que não pode, com o motivo. */
export interface EndChoices {
  readonly accepted: readonly FlowElement[];
  readonly refused: readonly RefusedElement[];
}

export interface EndChoicesParams {
  readonly elements: readonly FlowElement[];
  readonly sides: MessageFlowSides;
  readonly member: FlowEndMember;
}

export function endChoices({
  elements,
  sides,
  member,
}: EndChoicesParams): EndChoices {
  const accepted: FlowElement[] = [];
  const refused: RefusedElement[] = [];
  for (const element of elements) {
    const reason = refusalOfKind({ sides, kind: element.kind, member });
    if (reason === undefined) {
      accepted.push(element);
    } else {
      refused.push({ ...element, reason });
    }
  }
  return { accepted, refused };
}

export interface ParticipantsForEnd {
  readonly collaboration: Collaboration;
  /** A ponta que se escolhe. */
  readonly end: MessageFlowEnd;
  /** A outra ponta do mesmo fluxo. */
  readonly opposite: MessageFlowEnd;
}

/**
 * Os participantes que a ponta oferece: todos menos o da outra, porque o fluxo não liga dois pontos do mesmo
 * participante. O que já está na ponta continua na lista, mesmo quando repete o da outra, para o problema apontado ter
 * o que mostrar.
 */
export function participantsForEnd({
  collaboration,
  end,
  opposite,
}: ParticipantsForEnd): readonly Participant[] {
  return collaboration.participants.filter(
    ({ id }) => id === end.participantRef || id !== opposite.participantRef,
  );
}
