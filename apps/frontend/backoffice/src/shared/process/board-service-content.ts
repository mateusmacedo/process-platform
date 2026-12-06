import type { BoardSummary, CardData } from '@/shared/api/board-contract';

import type { UnknownRecord } from './stored-values';

/** Um membro do espaço de trabalho, com o nome que a lista mostra como responsável do card. */
export interface WorkspaceMemberName {
  readonly personId: string;
  readonly name: string;
}

/** Os cards de uma coluna do serviço `board`, na ordem da coluna. */
export interface ServiceColumnCards {
  readonly columnId: string;
  readonly cards: readonly CardData[];
}

export interface ServiceBoardContentParams {
  /** O quadro como o serviço o devolve: o prefixo dos códigos e o campo de transição com os roteiros. */
  readonly summary: Pick<BoardSummary, 'codePrefix' | 'legacyBindings'>;
  readonly columns: readonly ServiceColumnCards[];
  /** Os membros do espaço; sem eles, os cards ficam sem o nome do responsável. */
  readonly people?: readonly WorkspaceMemberName[];
}

/** Uma pessoa do quadro, como `config.people`. */
export interface PersonContent {
  readonly id: string;
  readonly name: string;
}

export interface BoardConfigContent {
  readonly keyPrefix: string;
  readonly people: readonly PersonContent[];
}

/** Um card da coluna, só com o que a leitura das execuções e das tarefas usa. */
export interface CardContent {
  readonly id: string;
  readonly title: string;
  readonly number: number;
  readonly assigneeId?: string;
  /** A execução do processo do card, do campo de transição `legacyProcess`. */
  readonly process?: UnknownRecord;
  /** A etapa do processo do pai que o card executa, do campo de transição `legacyStepOf`. */
  readonly stepOf?: UnknownRecord;
}

export interface LaneContent {
  readonly id: string;
  readonly cards: readonly CardContent[];
}

/** O conteúdo de um quadro no formato que o quadro gravava, o que `readBoardCard` e `readRunningCards` leem. */
export interface ServiceBoardContent {
  readonly config: BoardConfigContent;
  /** Os roteiros das versões de processo, como o campo de transição do quadro os guarda. */
  readonly processes: unknown;
  readonly lanes: readonly LaneContent[];
}

function cardContent(card: CardData): CardContent {
  return {
    id: card.id,
    title: card.title,
    number: card.number,
    assigneeId: card.assigneeId ?? undefined,
    process: card.legacyProcess ?? undefined,
    stepOf: card.legacyStepOf ?? undefined,
  };
}

function laneContent(column: ServiceColumnCards): LaneContent {
  return { id: column.columnId, cards: column.cards.map(cardContent) };
}

function personContent(member: WorkspaceMemberName): PersonContent {
  return { id: member.personId, name: member.name };
}

/**
 * Traduz o quadro do serviço `board`, com os cards das colunas lidas, para o formato do conteúdo que o quadro gravava,
 * para as execuções e as tarefas serem lidas da mesma forma nos dois modos: o prefixo e os membros vão para `config`,
 * os roteiros vêm do campo de transição do quadro, e a execução e a etapa de cada card, dos campos de transição dele.
 */
export function serviceBoardContent(
  params: ServiceBoardContentParams,
): ServiceBoardContent {
  const { summary, columns, people = [] } = params;
  return {
    config: {
      keyPrefix: summary.codePrefix,
      people: people.map(personContent),
    },
    processes: summary.legacyBindings?.processes ?? [],
    lanes: columns.map(laneContent),
  };
}
