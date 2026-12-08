import {
  isFilledText,
  isRecord,
  keepValid,
} from '@/shared/process/stored-values';
import { type BoardCard, type BoardLane, updateCardIn } from './board';
import type { CardRelation } from './card-extras';

/** A relação aponta o card `cardId` do quadro `boardId`. */
export interface RelationTarget {
  readonly boardId: string;
  readonly cardId: string;
}

interface SameTargetParams {
  readonly relation: RelationTarget;
  readonly target: RelationTarget;
}

/** Diz se a relação aponta o mesmo card do mesmo quadro. */
export function isSameTarget({ relation, target }: SameTargetParams): boolean {
  return (
    relation.boardId === target.boardId && relation.cardId === target.cardId
  );
}

interface HasRelationParams {
  readonly card: BoardCard;
  readonly target: RelationTarget;
}

export function hasRelation({ card, target }: HasRelationParams): boolean {
  const relations = card.relations ?? [];
  return relations.some((relation) => isSameTarget({ relation, target }));
}

export interface AddRelationParams {
  readonly lanes: readonly BoardLane[];
  readonly cardId: string;
  readonly relation: CardRelation;
}

/**
 * O card passa a se relacionar com o card de outro quadro. Repetir a mesma relação só atualiza o código, o título e o
 * nome do quadro guardados, sem duplicar: a gravação no outro quadro pode ser repetida sem efeito novo.
 */
export function addRelation(params: AddRelationParams): readonly BoardLane[] {
  const { lanes, cardId, relation } = params;
  return updateCardIn({
    lanes,
    cardId,
    update: (card) => {
      const current = card.relations ?? [];
      const existing = current.find((item) =>
        isSameTarget({ relation: item, target: relation }),
      );
      if (existing === undefined) {
        return { ...card, relations: [...current, relation] };
      }
      const unchanged =
        existing.key === relation.key &&
        existing.title === relation.title &&
        existing.boardName === relation.boardName;
      if (unchanged) {
        return card;
      }
      const updated = current.map((item) =>
        item === existing ? relation : item,
      );
      return { ...card, relations: updated };
    },
  });
}

export interface RemoveRelationParams {
  readonly lanes: readonly BoardLane[];
  readonly cardId: string;
  readonly target: RelationTarget;
}

/** O card deixa de se relacionar com o card do outro quadro; sem a relação, o quadro volta como veio. */
export function removeRelation(
  params: RemoveRelationParams,
): readonly BoardLane[] {
  const { lanes, cardId, target } = params;
  return updateCardIn({
    lanes,
    cardId,
    update: (card) => {
      if (!hasRelation({ card, target })) {
        return card;
      }
      const relations = (card.relations ?? []).filter(
        (relation) => !isSameTarget({ relation, target }),
      );
      return {
        ...card,
        relations: relations.length > 0 ? relations : undefined,
      };
    },
  });
}

/** Como a relação aparece no histórico e nos anúncios: `PES-3 Admissão: Marina (Pessoas)`. */
export function relationText(relation: CardRelation): string {
  return `${relation.key} ${relation.title} (${relation.boardName})`;
}

function toRelation(value: unknown): CardRelation | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.boardId) ||
    !isFilledText(value.cardId) ||
    typeof value.boardName !== 'string' ||
    typeof value.key !== 'string' ||
    typeof value.title !== 'string'
  ) {
    return null;
  }
  return {
    boardId: value.boardId,
    boardName: value.boardName,
    cardId: value.cardId,
    key: value.key,
    title: value.title,
  };
}

/** Relações gravadas, sem repetir o mesmo card; a fora do formato sai sem invalidar o card. */
export function toRelations(
  value: unknown,
): readonly CardRelation[] | undefined {
  const relations = keepValid({ value, parse: toRelation });
  if (relations === undefined) {
    return undefined;
  }
  const unique: CardRelation[] = [];
  for (const relation of relations) {
    const repeated = unique.some((item) =>
      isSameTarget({ relation: item, target: relation }),
    );
    if (!repeated) {
      unique.push(relation);
    }
  }
  return unique;
}
