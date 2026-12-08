import { succeeded } from '@/shared/api/api-result';
import type { RelationData } from '@/shared/api/card-extras-contract';
import type { CardTreeApi } from '@/shared/api/card-tree-api';

import { withoutId } from './fake-board-changes';
import { CONFLICT, NOT_FOUND, refusal } from './fake-board-records';
import type { FakeWorld } from './fake-board-world';
import { changedCard } from './fake-card-core';

type RelationsApi = Pick<CardTreeApi, 'listRelations' | 'chooseRelation'>;

interface RelationOfParams {
  readonly world: FakeWorld;
  readonly cardId: string;
}

function relationOf({ world, cardId }: RelationOfParams): RelationData[] {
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

function chooseRelationRoute(world: FakeWorld): CardTreeApi['chooseRelation'] {
  return (choice) =>
    world.handle({
      call: { method: 'chooseRelation', ...choice },
      run: () =>
        world.onCard({
          cardId: choice.cardId,
          run: (found) => {
            const other = world.findCard(choice.relatedCardId);
            if (!other) {
              return refusal(NOT_FOUND);
            }
            if (other.board.id === found.board.id) {
              return refusal(CONFLICT);
            }
            const theirs = withoutId({
              ids: other.card.relatedCardIds,
              id: found.card.id,
            });
            world.changeCard({
              cardId: other.card.id,
              change: (current) => ({
                ...current,
                relatedCardIds: choice.on ? [...theirs, found.card.id] : theirs,
              }),
            });
            const mine = withoutId({
              ids: found.card.relatedCardIds,
              id: other.card.id,
            });
            return changedCard({
              world,
              cardId: found.card.id,
              change: (current) => ({
                ...current,
                relatedCardIds: choice.on ? [...mine, other.card.id] : mine,
              }),
            });
          },
        }),
    });
}

export function createFakeRelations(world: FakeWorld): RelationsApi {
  return {
    listRelations: (card) =>
      world.handle({
        call: { method: 'listRelations' },
        run: () =>
          world.onCard({
            cardId: card.cardId,
            run: (found) =>
              succeeded(
                found.card.relatedCardIds.flatMap((id) =>
                  relationOf({ world, cardId: id }),
                ),
              ),
          }),
      }),
    chooseRelation: chooseRelationRoute(world),
  };
}
