import { failed } from '@/shared/api/api-result';
import { boardStorageKey } from '@/shared/board/storage-keys';
import type { Board, CardRelation } from '../model/board';
import { boardOfDocument } from '../model/board-document';
import { cardOf, processBoard } from '../model/process-test-data';
import { parseStoredBoard, serializeBoard } from '../model/storage';
import { createFakeBoardsApi, storedDocument } from './boards-api-test-kit';
import {
  createBrowserRelatedBoards,
  createHttpRelatedBoards,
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

function seededApi() {
  const api = createFakeBoardsApi();
  api.documents.set(
    BOARD_ID,
    storedDocument({
      id: BOARD_ID,
      name: 'Pessoas',
      revision: 1,
      board: peopleBoard(),
    }),
  );
  return api;
}

function storedBoard(api: ReturnType<typeof createFakeBoardsApi>): Board {
  const document = api.documents.get(BOARD_ID);
  const board = document ? boardOfDocument(document) : null;
  if (board === null) {
    throw new Error('O quadro de destino sumiu da API simulada.');
  }
  return board;
}

describe('createHttpRelatedBoards', () => {
  it('lista os cards e grava a outra ponta na revisão seguinte', async () => {
    const api = seededApi();
    const related = createHttpRelatedBoards(api);

    const read = await related.cards(BOARD_ID);
    const result = await related.mirror(request());

    expect(read.ok && read.cards.map((card) => card.key)).toEqual(['QD-3']);
    expect(result).toEqual({ ok: true });
    expect(api.documents.get(BOARD_ID)?.revision).toBe(2);
    expect(cardOf({ board: storedBoard(api), cardId: 'a' }).relations).toEqual([
      notebooks,
    ]);
  });

  it('lê de novo e reaplica quando outra pessoa gravou o quadro no meio', async () => {
    const api = seededApi();
    let conflicts = 1;
    const update: typeof api.update = (document) => {
      if (conflicts > 0) {
        conflicts -= 1;
        return Promise.resolve(failed({ kind: 'conflict', status: 412 }));
      }
      return api.update(document);
    };

    const result = await createHttpRelatedBoards({ ...api, update }).mirror(
      request(),
    );

    expect(result).toEqual({ ok: true });
    expect(cardOf({ board: storedBoard(api), cardId: 'a' }).relations).toEqual([
      notebooks,
    ]);
  });

  it('desiste depois de três conflitos seguidos', async () => {
    const api = seededApi();
    const update: typeof api.update = () =>
      Promise.resolve(failed({ kind: 'conflict', status: 412 }));

    const result = await createHttpRelatedBoards({ ...api, update }).mirror(
      request(),
    );

    expect(result.ok).toBe(false);
  });

  it('não grava quando a ponta já está lá', async () => {
    const api = seededApi();
    const related = createHttpRelatedBoards(api);
    await related.mirror(request());

    await related.mirror(request());

    expect(api.documents.get(BOARD_ID)?.revision).toBe(2);
  });

  it('aceita tirar a ponta de um quadro que já não existe e recusa acrescentar nele', async () => {
    const related = createHttpRelatedBoards(createFakeBoardsApi());

    expect(await related.mirror(request({ mode: 'remove' }))).toEqual({
      ok: true,
    });
    expect((await related.mirror(request())).ok).toBe(false);
    expect((await related.cards(BOARD_ID)).ok).toBe(false);
  });

  it('repassa a falha de gravação e recusa o card que saiu do quadro', async () => {
    const api = seededApi();
    const related = createHttpRelatedBoards(api);

    expect(await related.mirror(request({ cardId: 'sumiu' }))).toEqual({
      ok: false,
      message: MISSING_RELATED,
    });
    const update: typeof api.update = () =>
      Promise.resolve(failed({ kind: 'server', status: 500 }));
    const failing = await createHttpRelatedBoards({ ...api, update }).mirror(
      request(),
    );
    expect(failing.ok).toBe(false);
  });

  it('recusa o quadro que esta versão do painel não lê', async () => {
    const api = createFakeBoardsApi();
    api.documents.set(BOARD_ID, {
      id: BOARD_ID,
      name: 'Pessoas',
      revision: 1,
      schemaVersion: 99,
      board: {},
    });
    const related = createHttpRelatedBoards(api);

    expect(await related.cards(BOARD_ID)).toEqual({
      ok: false,
      message: UNREADABLE_RELATED,
    });
    expect(await related.mirror(request())).toEqual({
      ok: false,
      message: UNREADABLE_RELATED,
    });
  });
});
