import { succeeded } from '@/shared/api/api-result';
import type { CardTreeApi } from '@/shared/api/card-tree-api';
import { withoutId } from './fake-board-changes';
import {
  boardCards,
  type CardOnBoardParams,
  CONFLICT,
  type FakeBoard,
  type FakeCard,
  type FakeColumn,
  type FoundCard,
  NOT_FOUND,
  pageOf,
  refusal,
  treeOf,
} from './fake-board-records';
import { cardOf } from './fake-board-views';
import type { FakeWorld } from './fake-board-world';
import { blankCard, changedCard } from './fake-card-core';
import { createFakeRelations } from './fake-card-relations';

interface CardIdOnBoardParams {
  readonly board: FakeBoard;
  readonly cardId: string;
}

function cardOnBoard({
  board,
  cardId,
}: CardIdOnBoardParams): FakeCard | undefined {
  return boardCards(board).find((card) => card.id === cardId);
}

/** A marca que o serviço põe no título da cópia da raiz; as cópias dos descendentes ficam com o título original. */
const COPY_MARK = ' (cópia)';

interface CopyTreeParams {
  readonly world: FakeWorld;
  readonly found: FoundCard;
}

/** A cópia de cada card da árvore, pelo id do original; o filho copiado aponta para a cópia do pai. */
function treeCopies({
  world,
  found,
}: CopyTreeParams): ReadonlyMap<string, FakeCard> {
  const { board, card } = found;
  const copies = new Map<string, FakeCard>();
  for (const original of treeOf({ board, card })) {
    const parentCopy = copies.get(original.parentId ?? '');
    const isRoot = original.id === card.id;
    const draft = {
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
    };
    copies.set(original.id, blankCard({ world, draft }));
  }
  return copies;
}

/** Copia a árvore do card, cada cópia logo abaixo do original, e devolve a cópia da raiz com o quadro novo. */
function copyTree({ world, found }: CopyTreeParams): CardOnBoardParams {
  const copies = treeCopies({ world, found });
  const columns = found.board.columns.map((column) => ({
    ...column,
    cards: column.cards.flatMap((original) => {
      const copy = copies.get(original.id);
      return copy ? [original, copy] : [original];
    }),
  }));
  const board = { ...found.board, columns };
  world.saveBoard(board);
  const card = copies.get(found.card.id) ?? found.card;
  return { board, card };
}

function chooseParentRoute(world: FakeWorld): CardTreeApi['chooseParent'] {
  return (choice) =>
    world.handle({
      call: { method: 'chooseParent', ...choice },
      run: () =>
        world.onCard({
          cardId: choice.cardId,
          run: ({ board, card }) => {
            if (choice.parentId === null) {
              return changedCard({
                world,
                cardId: card.id,
                change: (current) => ({ ...current, parentId: null }),
              });
            }
            const parent = cardOnBoard({ board, cardId: choice.parentId });
            if (!parent) {
              return refusal(NOT_FOUND);
            }
            if (treeOf({ board, card }).includes(parent)) {
              return refusal(CONFLICT);
            }
            return changedCard({
              world,
              cardId: card.id,
              change: (current) => ({ ...current, parentId: parent.id }),
            });
          },
        }),
    });
}

function chooseBlockerRoute(world: FakeWorld): CardTreeApi['chooseBlocker'] {
  return (choice) =>
    world.handle({
      call: { method: 'chooseBlocker', ...choice },
      run: () =>
        world.onCard({
          cardId: choice.cardId,
          run: ({ board, card }) => {
            if (!cardOnBoard({ board, cardId: choice.blockerId })) {
              return refusal(NOT_FOUND);
            }
            const others = withoutId({
              ids: card.blockedBy,
              id: choice.blockerId,
            });
            const blockedBy = choice.on
              ? [...others, choice.blockerId]
              : others;
            return changedCard({
              world,
              cardId: card.id,
              change: (current) => ({ ...current, blockedBy }),
            });
          },
        }),
    });
}

function archiveCardRoute(world: FakeWorld): CardTreeApi['archiveCard'] {
  return (command) =>
    world.handle({
      call: { method: 'archiveCard', ...command },
      run: () =>
        world.onCard({
          cardId: command.cardId,
          run: ({ board, card }) => {
            if (card.archived !== null) {
              return refusal(CONFLICT);
            }
            const archived = { at: world.now(), rootId: card.id };
            for (const member of treeOf({ board, card })) {
              world.changeCard({
                cardId: member.id,
                change: (current) => ({ ...current, archived }),
              });
            }
            return changedCard({
              world,
              cardId: card.id,
              change: (current) => current,
            });
          },
        }),
    });
}

interface RestoreTreeParams {
  readonly board: FakeBoard;
  readonly rootId: string;
}

/** As colunas com a árvore arquivada pela raiz de volta, no fim da coluna de cada card. */
function columnsWithTreeRestored({
  board,
  rootId,
}: RestoreTreeParams): FakeColumn[] {
  return board.columns.map((column) => {
    const restoring = column.cards
      .filter((member) => member.archived?.rootId === rootId)
      .map((member) => ({ ...member, archived: null }));
    const staying = column.cards.filter(
      (member) => member.archived?.rootId !== rootId,
    );
    return { ...column, cards: [...staying, ...restoring] };
  });
}

function restoreCardRoute(world: FakeWorld): CardTreeApi['restoreCard'] {
  return (command) =>
    world.handle({
      call: { method: 'restoreCard', ...command },
      run: () =>
        world.onCard({
          cardId: command.cardId,
          run: ({ board, card }) => {
            if (card.archived?.rootId !== card.id) {
              return refusal(CONFLICT);
            }
            const columns = columnsWithTreeRestored({
              board,
              rootId: card.id,
            });
            world.saveBoard({ ...board, columns });
            return changedCard({
              world,
              cardId: card.id,
              change: (current) => current,
            });
          },
        }),
    });
}

function listArchiveRoute(world: FakeWorld): CardTreeApi['listArchive'] {
  return (listing) =>
    world.handle({
      call: { method: 'listArchive' },
      run: () =>
        world.onBoard({
          boardId: listing.boardId,
          run: (board) => {
            const roots = boardCards(board).flatMap((card) =>
              card.archived?.rootId === card.id
                ? [{ card, at: card.archived.at }]
                : [],
            );
            roots.sort((a, b) => b.at.localeCompare(a.at));
            const page = pageOf({
              items: roots,
              cursor: listing.cursor,
              size: world.pageSize(),
            });
            const items = page.items.map((root) =>
              cardOf({ board, card: root.card }),
            );
            return succeeded({ items, nextCursor: page.nextCursor });
          },
        }),
    });
}

/** O pai, os bloqueios, o arquivo, a cópia e as relações do card; as relações valem nas duas pontas. */
export function createFakeCardTree(world: FakeWorld): CardTreeApi {
  return {
    chooseParent: chooseParentRoute(world),
    chooseBlocker: chooseBlockerRoute(world),
    archiveCard: archiveCardRoute(world),
    restoreCard: restoreCardRoute(world),
    copyCard: (command) =>
      world.handle({
        call: { method: 'copyCard', ...command },
        run: () =>
          world.onCard({
            cardId: command.cardId,
            run: (found) => {
              if (found.card.archived !== null) {
                return refusal(CONFLICT);
              }
              const copy = copyTree({ world, found });
              return succeeded(cardOf(copy));
            },
          }),
      }),
    listArchive: listArchiveRoute(world),
    ...createFakeRelations(world),
  };
}
