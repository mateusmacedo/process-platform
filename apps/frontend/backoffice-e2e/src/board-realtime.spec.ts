import { expect, type Locator, type Page } from '@playwright/test';

import { card, cardTitles, openBoard } from './support/board-screen';
import { MAIN_BOARD_ID } from './support/board-service/baseline';
import type { CardRecord } from './support/board-service/records';
import type { BoardWorld } from './support/board-service/world';
import type { RealtimeChange } from './support/realtime/realtime-channel';
import { E2E_WORKSPACE, test } from './support/session-test';

const BOARD_READ = `/panel-api/v1/workspaces/${E2E_WORKSPACE.id}/boards/${MAIN_BOARD_ID}`;
const BOARD_RESOURCE = `board:${MAIN_BOARD_ID}`;

/** Conta as leituras do quadro aberto (`GET .../boards/{boardId}`), que a tela faz ao reler. */
class BoardReads {
  count = 0;

  constructor(page: Page) {
    page.on('request', (request) => {
      const path = new URL(request.url()).pathname;
      if (request.method() === 'GET' && path === BOARD_READ) {
        this.count += 1;
      }
    });
  }
}

interface ElsewhereRename {
  readonly board: BoardWorld;
  readonly from: string;
  readonly to: string;
}

/** Outra pessoa renomeia o card direto no serviço, com a tela aberta: o card passa a uma revisão que a tela não leu. */
function renameElsewhere({ board, from, to }: ElsewhereRename): CardRecord {
  const original = board.cardByTitle(from);
  if (original === undefined) {
    throw new Error(`A base do e2e não tem o card ${from}.`);
  }
  return board.saveCard({
    ...original,
    title: to,
    revision: original.revision + 1,
  });
}

/** O aviso do registro de mudanças do `board` para o card como está gravado. */
function cardChange(saved: CardRecord): RealtimeChange {
  return {
    resource: { type: 'card', id: saved.id, revision: saved.revision },
    scope: { boardId: saved.boardId, cardId: saved.id },
  };
}

function reconnecting(page: Page): Locator {
  return page.getByRole('status').filter({ hasText: 'Reconectando…' });
}

test.describe('quadro kanban: tempo real', () => {
  test('relê o quadro quando um card muda em outro lugar e não relê a revisão repetida', async ({
    page,
    board,
    realtime,
  }) => {
    const reads = new BoardReads(page);
    await openBoard(page);
    await realtime.waitUntilWatching(BOARD_RESOURCE);
    const readsBefore = reads.count;

    const first = renameElsewhere({
      board,
      from: 'Item 1',
      to: 'Item 1 revisto',
    });
    await realtime.change(cardChange(first));
    await expect(cardTitles(page, 'A fazer')).toHaveText([
      'Item 1 revisto',
      'Item 2',
      'Item 3',
    ]);
    expect(reads.count).toBe(readsBefore + 1);

    await realtime.change(cardChange(first));
    const second = renameElsewhere({
      board,
      from: 'Item 2',
      to: 'Item 2 revisto',
    });
    await realtime.change(cardChange(second));
    await expect(card(page, 'Item 2 revisto')).toBeVisible();
    expect(reads.count).toBe(readsBefore + 2);
  });

  test('avisa a queda com "Reconectando…" e, na volta, relê o que mudou durante ela', async ({
    page,
    board,
    realtime,
  }) => {
    const reads = new BoardReads(page);
    await openBoard(page);
    await realtime.waitUntilWatching(BOARD_RESOURCE);

    await realtime.drop();
    await expect(reconnecting(page)).toBeVisible();
    const changed = renameElsewhere({
      board,
      from: 'Item 3',
      to: 'Item 3 revisto',
    });
    await realtime.change(cardChange(changed));
    await expect(card(page, 'Item 3')).toBeVisible();
    const readsDuringDrop = reads.count;

    realtime.restore();

    await expect(reconnecting(page)).toHaveCount(0);
    await expect(card(page, 'Item 3 revisto')).toBeVisible();
    expect(reads.count).toBeGreaterThan(readsDuringDrop);
    const resumed = realtime.connections().at(-1);
    expect(resumed?.lastEventId).toEqual(expect.any(String));
  });

  test('relê tudo quando o canal avisa que perdeu a continuidade', async ({
    page,
    board,
    realtime,
  }) => {
    await openBoard(page);
    await realtime.waitUntilWatching(BOARD_RESOURCE);
    renameElsewhere({ board, from: 'Item 2', to: 'Item 2 sem aviso' });
    await expect(card(page, 'Item 2')).toBeVisible();

    await realtime.reset();

    await expect(card(page, 'Item 2 sem aviso')).toBeVisible();
    await expect(card(page, 'Item 2')).toHaveCount(0);
  });
});
