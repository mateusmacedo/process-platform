import { succeeded } from '@/shared/api/api-result';
import type { CardApi } from '@/shared/api/card-api';

import { createFakeBoardApi } from './fake-board-api';
import { createFakeBoardCatalog } from './fake-board-catalog';
import {
  type ActivitySeed,
  activityFrom,
  type BoardSeed,
  boardFrom,
} from './fake-board-seeds';
import {
  createFakeWorld,
  type FailNextParams,
  type FakePerson,
  type ReceivedCall,
} from './fake-board-world';
import { createFakeCardCore } from './fake-card-core';
import { createFakeCardDetails } from './fake-card-details';
import { createFakeCardExtras } from './fake-card-extras';
import { createFakeCardProcess } from './fake-card-process';
import { createFakeCardTree } from './fake-card-tree';
import type { BoardServiceApi } from './intent-acceptance';

export { CURRENT_PERSON_ID } from './fake-board-records';
export type {
  AttachmentSeed,
  CardSeed,
  CardTypeSeed,
  ColumnSeed,
  CommentSeed,
} from './fake-board-seeds';
export type { SimulatedFailure } from './fake-board-world';
export type { ActivitySeed, BoardSeed, FailNextParams, ReceivedCall };

export interface SeedActivityParams {
  readonly cardId: string;
  /** Do registro mais recente ao mais antigo. */
  readonly entries: readonly ActivitySeed[];
}

export interface EditElsewhereParams {
  readonly cardId: string;
  readonly title: string;
}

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
  /** O histórico do card. */
  readonly seedActivity: (params: SeedActivityParams) => void;
  /** A próxima chamada do método falha assim; a falha não consome a chave. */
  readonly failNext: (params: FailNextParams) => void;
  /** Muda o card por fora, como outra pessoa, subindo a revisão dele. */
  readonly editElsewhere: (params: EditElsewhereParams) => void;
  /** Itens por página nas leituras paginadas. */
  readonly pageSize: () => number;
  readonly setPageSize: (size: number) => void;
}

export function createFakeBoardService(): FakeBoardService {
  const world = createFakeWorld();
  const cards: CardApi = {
    ...createFakeCardCore(world),
    ...createFakeCardDetails(world),
    ...createFakeCardTree(world),
    ...createFakeCardExtras(world),
    ...createFakeCardProcess(world),
  };
  return {
    board: { ...createFakeBoardApi(world), ...createFakeBoardCatalog(world) },
    cards,
    people: {
      workspace: () =>
        world.handle({
          call: { method: 'workspace' },
          run: () => succeeded({ members: world.members() }),
        }),
    },
    calls: world.calls,
    pageSize: world.pageSize,
    setPageSize: world.setPageSize,
    seed(seed) {
      world.saveBoard(boardFrom({ world, seed }));
    },
    seedMembers: world.setMembers,
    seedActivity({ cardId, entries }) {
      world.setActivity({
        cardId,
        entries: entries.map((entry) => activityFrom({ world, seed: entry })),
      });
    },
    failNext: world.failNext,
    editElsewhere({ cardId, title }) {
      world.changeCard({
        cardId,
        change: (card) => ({ ...card, title, revision: card.revision + 1 }),
      });
    },
  };
}
