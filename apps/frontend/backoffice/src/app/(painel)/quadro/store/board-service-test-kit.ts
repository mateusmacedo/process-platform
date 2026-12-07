import { succeeded } from '@/shared/api/api-result';
import type { CardApi } from '@/shared/api/card-api';

import { createFakeBoardApi } from './fake-board-api';
import { createFakeBoardCatalog } from './fake-board-catalog';
import { CURRENT_PERSON_ID } from './fake-board-records';
import {
  type ActivitySeed,
  type AttachmentSeed,
  activityFrom,
  type BoardSeed,
  boardFrom,
  type CardSeed,
  type CardTypeSeed,
  type ColumnSeed,
  type CommentSeed,
} from './fake-board-seeds';
import {
  createFakeWorld,
  type FakePerson,
  type ReceivedCall,
  type SimulatedFailure,
} from './fake-board-world';
import { createFakeCardCore } from './fake-card-core';
import { createFakeCardDetails } from './fake-card-details';
import { createFakeCardExtras } from './fake-card-extras';
import { createFakeCardTree } from './fake-card-tree';
import type { BoardServiceApi } from './intent-acceptance';

export {
  type ActivitySeed,
  type AttachmentSeed,
  type BoardSeed,
  type CardSeed,
  type CardTypeSeed,
  type ColumnSeed,
  type CommentSeed,
  CURRENT_PERSON_ID,
  type ReceivedCall,
  type SimulatedFailure,
};

/**
 * O serviço `board` simulado em memória, na porta do quadro: guarda quadros, colunas e cards, e reproduz o que os
 * testes precisam das regras dele (revisão, limite da coluna, tipo com campos, arquivo, relações, comentários, recibo
 * da mesma chave), falhando quando o teste pede.
 */
export interface FakeBoardService extends BoardServiceApi {
  readonly calls: readonly ReceivedCall[];
  readonly seed: (board: BoardSeed) => void;
  /** Os membros do espaço, que podem ser responsáveis e dão o nome de quem agiu. */
  readonly seedMembers: (members: readonly FakePerson[]) => void;
  /** O histórico do card, do registro mais recente ao mais antigo. */
  readonly seedActivity: (
    cardId: string,
    entries: readonly ActivitySeed[],
  ) => void;
  /** A próxima chamada do método falha assim; a falha não consome a chave. */
  readonly failNext: (method: string, failure: SimulatedFailure) => void;
  /** Muda o card por fora, como outra pessoa, subindo a revisão dele. */
  readonly editElsewhere: (cardId: string, title: string) => void;
  /** Itens por página nas leituras paginadas. */
  pageSize: number;
}

export function createFakeBoardService(): FakeBoardService {
  const world = createFakeWorld();
  const cards: CardApi = {
    ...createFakeCardCore(world),
    ...createFakeCardDetails(world),
    ...createFakeCardTree(world),
    ...createFakeCardExtras(world),
  };
  return {
    board: { ...createFakeBoardApi(world), ...createFakeBoardCatalog(world) },
    cards,
    people: {
      workspace: () =>
        world.handle({ method: 'workspace' }, () =>
          succeeded({ members: world.members }),
        ),
    },
    calls: world.calls,
    get pageSize() {
      return world.settings.pageSize;
    },
    set pageSize(size: number) {
      world.settings.pageSize = size;
    },
    seed(seed) {
      world.boards.set(seed.id, boardFrom(world, seed));
    },
    seedMembers(members) {
      world.members.splice(0, world.members.length, ...members);
    },
    seedActivity(cardId, entries) {
      world.activity.set(
        cardId,
        entries.map((entry) => activityFrom(world, entry)),
      );
    },
    failNext: world.failNext,
    editElsewhere(cardId, title) {
      const found = world.findCard(cardId);
      if (found) {
        found.card.title = title;
        found.card.revision += 1;
      }
    },
  };
}
