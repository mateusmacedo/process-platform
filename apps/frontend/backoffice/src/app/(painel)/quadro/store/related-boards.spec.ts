import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import { createFakeBoardService } from './board-service-test-kit';
import { createServiceRelatedBoards } from './related-boards';

const BOARD_ID = 'board-2';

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
    service.setPageSize(1);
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
    service.failNext({
      method: 'viewBoard',
      failure: {
        kind: 'not-found',
        status: 404,
        code: 'not_found',
      },
    });
    const missing = await related.cards(BOARD_ID);
    service.failNext({
      method: 'listCards',
      failure: {
        kind: 'server',
        status: 502,
        code: 'board_unavailable',
      },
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
});
