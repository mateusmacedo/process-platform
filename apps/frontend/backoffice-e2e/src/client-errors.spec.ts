import { expect, type Page } from '@playwright/test';

import { openBoard } from './support/board-screen';
import { seedBinding } from './support/board-setup';
import type { ClientEventLog } from './support/client-events';
import { purchaseProcess } from './support/process-documents';
import { test } from './support/session-test';

const CARD_ID = 'item-4';
const PURCHASE_ID = 'process-purchase';
const BOARDS_ROUTE = /\/panel-api\/v1\/workspaces\/[^/]+\/boards(\?|$)/;
const SECRET_TEXT = 'senha do banco: hunter2';

const MEASURE_KINDS = new Set([
  'web_vital',
  'screen_ready',
  'action_abandoned',
]);

/** Os relatos de erro, sem as medidas de uso que toda tela manda. */
function failuresOf(log: ClientEventLog) {
  return log.events.filter((event) => !MEASURE_KINDS.has(String(event.kind)));
}

/** Faz a primeira data que a tela desenhar lançar um erro, com um texto que não pode sair do navegador. */
async function breakDates(page: Page): Promise<void> {
  await page.addInitScript((message) => {
    Object.defineProperty(Intl.DateTimeFormat.prototype, 'format', {
      get() {
        throw new TypeError(message);
      },
    });
  }, SECRET_TEXT);
}

test.describe('erro que só o navegador vê', () => {
  test('relata a tela que quebrou, sem a mensagem do erro', async ({
    page,
    board,
    processes,
    runs,
    clientEvents,
  }) => {
    processes.seed(purchaseProcess());
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: PURCHASE_ID },
    });
    runs.startOnCard({ cardId: CARD_ID, bindingKey: PURCHASE_ID });
    await breakDates(page);

    await page.goto('/processos/execucao');

    await expect(
      page.getByText('Algo deu errado ao abrir esta página.'),
    ).toBeVisible();
    await expect
      .poll(() => clientEvents.ofKind('screen_error'))
      .toEqual([
        {
          kind: 'screen_error',
          route: '/processos/execucao',
          errorName: 'TypeError',
        },
      ]);
    expect(JSON.stringify(clientEvents.events)).not.toContain('hunter2');
  });

  test('relata o erro de script uma vez, com a tela em uso', async ({
    page,
    clientEvents,
  }) => {
    await openBoard(page);

    for (let round = 0; round < 2; round += 1) {
      await page.evaluate((message) => {
        setTimeout(() => {
          throw new RangeError(message);
        });
      }, SECRET_TEXT);
    }

    await expect
      .poll(() => failuresOf(clientEvents))
      .toEqual([
        { kind: 'script_error', route: '/quadro', errorName: 'RangeError' },
      ]);
  });

  test('relata o pedido sem resposta pelo modelo da rota', async ({
    page,
    clientEvents,
  }) => {
    await page.route(BOARDS_ROUTE, (route) => route.abort());

    await page.goto('/quadro');

    await expect(
      page.getByRole('alert').filter({
        hasText: 'Não foi possível falar com o servidor.',
      }),
    ).toBeVisible();
    await expect
      .poll(() => clientEvents.ofKind('request_failed'))
      .toEqual([
        {
          kind: 'request_failed',
          route: '/quadro',
          method: 'GET',
          apiRoute: '/panel-api/v1/workspaces/{id}/boards',
          reason: 'network',
          durationMs: expect.any(Number),
        },
      ]);
  });
});

test.describe('código do atendimento', () => {
  test('aparece na falha do servidor, com o botão de copiar', async ({
    page,
    mockScenario,
    clientEvents,
  }) => {
    await mockScenario.start('unavailable');

    await page.goto('/quadro');

    const failure = page
      .getByRole('alert')
      .filter({ hasText: 'Não foi possível carregar os quadros.' });
    await expect(failure).toContainText(/Código do atendimento: [\w-]{36}/);
    await expect(
      failure.getByRole('button', { name: 'Copiar código' }),
    ).toBeVisible();
    expect(failuresOf(clientEvents)).toEqual([]);
  });
});
