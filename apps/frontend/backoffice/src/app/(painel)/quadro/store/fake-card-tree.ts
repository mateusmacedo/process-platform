import { succeeded } from '@/shared/api/api-result';
import type { RelationData } from '@/shared/api/card-extras-contract';
import type { CardTreeApi } from '@/shared/api/card-tree-api';
import {
  boardCards,
  cardOf,
  type FakeBoard,
  type FakeCard,
  type FoundCard,
  pageOf,
  refusal,
  treeOf,
} from './fake-board-records';
import type { FakeWorld } from './fake-board-world';
import { blankCard, changedCard } from './fake-card-core';

function cardOnBoard(board: FakeBoard, cardId: string): FakeCard | undefined {
  return boardCards(board).find((card) => card.id === cardId);
}

function relationOf(world: FakeWorld, cardId: string): RelationData[] {
  const found = world.findCard(cardId);
  if (!found) {
    return [];
  }
  const { board, card } = found;
  return [
    {
      cardId: card.id,
      code: `${board.codePrefix}-${card.number}`,
      title: card.title,
      boardId: board.id,
      boardName: board.name,
      archived: card.archived !== null,
    },
  ];
}

function withoutId(ids: readonly string[], id: string): string[] {
  return ids.filter((other) => other !== id);
}

/** A marca que o serviço põe no título da cópia da raiz; as cópias dos descendentes ficam com o título original. */
const COPY_MARK = ' (cópia)';

/** A cópia de cada card da árvore, logo abaixo do original; o filho copiado aponta para a cópia do pai. */
function copyTree(world: FakeWorld, found: FoundCard): FakeCard {
  const { board, card } = found;
  const copies = new Map<string, FakeCard>();
  for (const original of treeOf(board, card)) {
    const parentCopy = copies.get(original.parentId ?? '');
    const isRoot = original.id === card.id;
    copies.set(
      original.id,
      blankCard(world, {
        columnId: original.columnId,
        title: isRoot ? `${original.title}${COPY_MARK}` : original.title,
        description: original.description,
        typeId: original.typeId,
        fields: { ...original.fields },
        labelIds: [...original.labelIds],
        dueDate: original.dueDate,
        checklist: original.checklist.map((entry) => ({ ...entry })),
        assigneeId: original.assigneeId,
        parentId: parentCopy ? parentCopy.id : original.parentId,
      }),
    );
  }
  for (const column of board.columns) {
    column.cards = column.cards.flatMap((original) => {
      const copy = copies.get(original.id);
      return copy ? [original, copy] : [original];
    });
  }
  return copies.get(card.id) ?? card;
}

/** O pai, os bloqueios, o arquivo, a cópia e as relações do card; as relações valem nas duas pontas. */
export function createFakeCardTree(world: FakeWorld): CardTreeApi {
  const { handle, onCard, onBoard } = world;
  return {
    chooseParent: (choice) =>
      handle({ method: 'chooseParent', ...choice }, () =>
        onCard(choice.cardId, (found) => {
          const { board, card } = found;
          if (choice.parentId === null) {
            card.parentId = null;
            return changedCard(found);
          }
          const parent = cardOnBoard(board, choice.parentId);
          if (!parent) {
            return refusal(404, 'not_found');
          }
          if (treeOf(board, card).includes(parent)) {
            return refusal(409, 'conflict');
          }
          card.parentId = parent.id;
          return changedCard(found);
        }),
      ),
    chooseBlocker: (choice) =>
      handle({ method: 'chooseBlocker', ...choice }, () =>
        onCard(choice.cardId, (found) => {
          const { board, card } = found;
          if (!cardOnBoard(board, choice.blockerId)) {
            return refusal(404, 'not_found');
          }
          const others = withoutId(card.blockedBy, choice.blockerId);
          card.blockedBy = choice.on ? [...others, choice.blockerId] : others;
          return changedCard(found);
        }),
      ),
    archiveCard: (command) =>
      handle({ method: 'archiveCard', ...command }, () =>
        onCard(command.cardId, (found) => {
          const { board, card } = found;
          if (card.archived !== null) {
            return refusal(409, 'conflict');
          }
          const archived = { at: world.now(), rootId: card.id };
          for (const member of treeOf(board, card)) {
            member.archived = archived;
          }
          return changedCard(found);
        }),
      ),
    restoreCard: (command) =>
      handle({ method: 'restoreCard', ...command }, () =>
        onCard(command.cardId, (found) => {
          const { board, card } = found;
          if (card.archived?.rootId !== card.id) {
            return refusal(409, 'conflict');
          }
          for (const column of board.columns) {
            const restoring = column.cards.filter(
              (member) => member.archived?.rootId === card.id,
            );
            for (const member of restoring) {
              member.archived = null;
            }
            column.cards = [
              ...column.cards.filter((member) => !restoring.includes(member)),
              ...restoring,
            ];
          }
          return changedCard(found);
        }),
      ),
    copyCard: (command) =>
      handle({ method: 'copyCard', ...command }, () =>
        onCard(command.cardId, (found) => {
          if (found.card.archived !== null) {
            return refusal(409, 'conflict');
          }
          const copy = copyTree(world, found);
          return succeeded(cardOf(found.board, copy));
        }),
      ),
    listArchive: (listing) =>
      handle({ method: 'listArchive' }, () =>
        onBoard(listing.boardId, (board) => {
          const roots = boardCards(board).flatMap((card) =>
            card.archived?.rootId === card.id
              ? [{ card, at: card.archived.at }]
              : [],
          );
          roots.sort((a, b) => b.at.localeCompare(a.at));
          const page = pageOf(roots, listing.cursor, world.settings.pageSize);
          const items = page.items.map((root) => cardOf(board, root.card));
          return succeeded({ items, nextCursor: page.nextCursor });
        }),
      ),
    listRelations: (card) =>
      handle({ method: 'listRelations' }, () =>
        onCard(card.cardId, (found) =>
          succeeded(
            found.card.relatedCardIds.flatMap((id) => relationOf(world, id)),
          ),
        ),
      ),
    chooseRelation: (choice) =>
      handle({ method: 'chooseRelation', ...choice }, () =>
        onCard(choice.cardId, (found) => {
          const other = world.findCard(choice.relatedCardId);
          if (!other) {
            return refusal(404, 'not_found');
          }
          if (other.board === found.board) {
            return refusal(409, 'conflict');
          }
          const mine = withoutId(found.card.relatedCardIds, other.card.id);
          const theirs = withoutId(other.card.relatedCardIds, found.card.id);
          found.card.relatedCardIds = choice.on
            ? [...mine, other.card.id]
            : mine;
          other.card.relatedCardIds = choice.on
            ? [...theirs, found.card.id]
            : theirs;
          return changedCard(found);
        }),
      ),
  };
}
