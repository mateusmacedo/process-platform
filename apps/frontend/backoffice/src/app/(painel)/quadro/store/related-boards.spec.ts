import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';
import { boardStorageKey } from '@/shared/board/storage-keys';

import type { Board, CardRelation } from '../model/board';
import { cardOf, processBoard } from '../model/process-test-data';
import { parseStoredBoard, serializeBoard } from '../model/storage';
import { createFakeBoardService } from './board-service-test-kit';
import {
  createBrowserRelatedBoards,
  createServiceRelatedBoards,
  MISSING_RELATED,
  type MirrorRequest,
  UNREADABLE_RELATED,
} from './related-boards';

const AT = '2026-11-26T12:00:00.000Z';
const BOARD_ID = 'board-2';

const notebooks: CardRelation = {
  boardId: 'board-1',
  boardName: 'Compras',
  cardId: 'card-1',
  key: 'CMP-1',
  title: 'Notebooks',
};

function peopleBoard(): Board {
  return processBoard({
    todo: [{ id: 'a', title: 'Admissão da Marina', number: 3 }],
  });
}

function request(params: Partial<MirrorRequest> = {}): MirrorRequest {
  return {
    boardId: BOARD_ID,
    cardId: 'a',
    relation: notebooks,
    mode: 'add',
    at: AT,
    ...params,
  };
}

describe('createBrowserRelatedBoards', () => {
  beforeEach(() => {
    localStorage.clear();
  });

  it('lista os cards do outro quadro gravado no navegador', async () => {
    localStorage.setItem(
      boardStorageKey(BOARD_ID),
      serializeBoard(peopleBoard()),
    );

    const read = await createBrowserRelatedBoards().cards(BOARD_ID);

    expect(read).toEqual({
      ok: true,
      cards: [
        {
          id: 'a',
          key: 'QD-3',
          title: 'Admissão da Marina',
          laneTitle: 'A fazer',
        },
      ],
    });
  });

  it('grava e tira a outra ponta da relação', async () => {
    const key = boardStorageKey(BOARD_ID);
    localStorage.setItem(key, serializeBoard(peopleBoard()));
    const related = createBrowserRelatedBoards();

    expect(await related.mirror(request())).toEqual({ ok: true });
    const added = parseStoredBoard(localStorage.getItem(key));
    expect(added && cardOf({ board: added, cardId: 'a' }).relations).toEqual([
      notebooks,
    ]);

    expect(await related.mirror(request({ mode: 'remove' }))).toEqual({
      ok: true,
    });
    const removed = parseStoredBoard(localStorage.getItem(key));
    expect(
      removed && cardOf({ board: removed, cardId: 'a' }).relations,
    ).toBeUndefined();
  });

  it('recusa acrescentar sem o outro quadro e aceita tirar dele', async () => {
    const related = createBrowserRelatedBoards();

    expect(await related.cards(BOARD_ID)).toEqual({
      ok: false,
      message: UNREADABLE_RELATED,
    });
    expect(await related.mirror(request())).toEqual({
      ok: false,
      message: UNREADABLE_RELATED,
    });
    expect(await related.mirror(request({ mode: 'remove' }))).toEqual({
      ok: true,
    });
  });

  it('recusa acrescentar ao card que saiu do outro quadro', async () => {
    localStorage.setItem(
      boardStorageKey(BOARD_ID),
      serializeBoard(peopleBoard()),
    );

    const result = await createBrowserRelatedBoards().mirror(
      request({ cardId: 'sumiu' }),
    );

    expect(result).toEqual({ ok: false, message: MISSING_RELATED });
  });
});

describe('createServiceRelatedBoards', () => {
  function serviceRelated() {
    const service = createFakeBoardService();
    service.seed({
      id: BOARD_ID,
      name: 'Pessoas',
      codePrefix: 'PS',
      columns: [
        {
          id: 'c-1',
          name: 'Admissão',
          cards: [
            { id: 'a', title: 'Marina' },
            { id: 'b', title: 'Rafael' },
          ],
        },
        { id: 'c-2', name: 'Feito', cards: [{ id: 'c', title: 'Paula' }] },
      ],
    });
    service.pageSize = 1;
    const related = createServiceRelatedBoards({
      api: service,
      workspaceId: 'w-1',
    });
    return { service, related };
  }

  it('lista os cards de todas as colunas e páginas do outro quadro', async () => {
    const { related } = serviceRelated();

    const read = await related.cards(BOARD_ID);

    expect(read).toEqual({
      ok: true,
      cards: [
        { id: 'a', key: 'PS-1', title: 'Marina', laneTitle: 'Admissão' },
        { id: 'b', key: 'PS-2', title: 'Rafael', laneTitle: 'Admissão' },
        { id: 'c', key: 'PS-3', title: 'Paula', laneTitle: 'Feito' },
      ],
    });
  });

  it('devolve a falha do quadro ou de uma página com o texto do code', async () => {
    const { service, related } = serviceRelated();
    service.failNext('viewBoard', {
      kind: 'not-found',
      status: 404,
      code: 'not_found',
    });
    const missing = await related.cards(BOARD_ID);
    service.failNext('listCards', {
      kind: 'server',
      status: 502,
      code: 'board_unavailable',
    });
    const unavailable = await related.cards(BOARD_ID);

    expect(missing).toEqual({
      ok: false,
      message: BOARD_ERROR_MESSAGES.not_found,
    });
    expect(unavailable).toEqual({
      ok: false,
      message: BOARD_ERROR_MESSAGES.board_unavailable,
    });
  });

  it('não grava a outra ponta, que o serviço grava junto', async () => {
    const { service, related } = serviceRelated();

    const result = await related.mirror(request());

    expect(result).toEqual({ ok: true });
    expect(service.calls).toEqual([]);
  });
});
