import {
  allCards,
  type Board,
  type BoardLane,
  type BoardPerson,
} from './board';
import {
  aggregateProgress,
  type ChildProgress,
  countedProgress,
} from './completion';
import { blockedCardIds } from './dependencies';
import { childCounts } from './hierarchy';

/** Consultas por id que as visões do quadro fazem a cada card desenhado. */
export interface CardLookups {
  /** Título de cada card que está na tela; serve para mostrar o nome do card pai. */
  readonly titles: ReadonlyMap<string, string>;
  /** Quantos filhos diretos cada card tem. */
  readonly childCounts: ReadonlyMap<string, number>;
  /** Descendentes na coluna de conclusão, quando o quadro tem uma. */
  readonly progress: ReadonlyMap<string, ChildProgress>;
  /** Nome de cada pessoa que pode ser responsável. */
  readonly people: ReadonlyMap<string, string>;
  /** Cards com bloqueador fora da coluna de conclusão. */
  readonly blocked: ReadonlySet<string>;
}

export interface CardLookupsParams {
  readonly board: Board;
  /** As colunas que estão na tela. */
  readonly shown: readonly BoardLane[];
  /** Quem pode ser responsável: os membros do espaço. */
  readonly people: readonly BoardPerson[];
}

/**
 * O progresso de cada card: o contado pelo serviço, quando ele contou, ou o das colunas na tela. Sem coluna de
 * conclusão não há progresso, e o card mostra só quantos filhos tem.
 */
export function boardProgress(
  board: Board,
): ReadonlyMap<string, ChildProgress> {
  const doneLaneId = board.config.doneLaneId;
  const progress = new Map(
    aggregateProgress({ lanes: board.lanes, doneLaneId }),
  );
  for (const card of allCards(board.lanes)) {
    if (card.children === undefined) {
      continue;
    }
    const counted =
      doneLaneId === undefined ? undefined : countedProgress(card.children);
    if (counted === undefined) {
      progress.delete(card.id);
    } else {
      progress.set(card.id, counted);
    }
  }
  return progress;
}

export function cardLookups(params: CardLookupsParams): CardLookups {
  const { board, shown } = params;

  const titles = new Map<string, string>();
  for (const card of allCards(shown)) {
    titles.set(card.id, card.title);
  }

  const people = new Map<string, string>();
  for (const person of params.people) {
    people.set(person.id, person.name);
  }

  return {
    titles,
    childCounts: childCounts(board.lanes),
    progress: boardProgress(board),
    people,
    blocked: blockedCardIds(board),
  };
}
