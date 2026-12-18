import { expect, type Page } from '@playwright/test';
import {
  actionResultSeed,
  automationExecutionSeed,
} from './support/board-service/automation-executions';
import { automationSeed } from './support/board-service/automations';
import { MAIN_BOARD_ID } from './support/board-service/baseline';
import { test } from './support/session-test';
import { openByMenu } from './support/side-menu';

const BOARD_GROUP = 'Quadro Beta';
const AUTOMATION_ID = 'aut-historico';
const NAME = 'Mover ao concluir';

async function openHistory(page: Page) {
  await page.goto('/');
  await openByMenu({ page, group: BOARD_GROUP, item: 'Automações' });
  await page.getByRole('button', { name: `Histórico de ${NAME}` }).click();
  return page.getByRole('dialog', { name: `Histórico de "${NAME}"` });
}

test.describe('automações: histórico de execuções', () => {
  test('mostra a situação e o resultado de cada ação, com o corte por limite de encadeamento', async ({
    page,
    board,
  }) => {
    board.saveAutomation(
      automationSeed({ boardId: MAIN_BOARD_ID, id: AUTOMATION_ID, name: NAME }),
    );
    board.seedAutomationExecutions(AUTOMATION_ID, [
      automationExecutionSeed({
        eventId: 'evt-aplicada',
        status: 'RAN',
        actions: [
          actionResultSeed(0, 'move_card', 'APPLIED'),
          actionResultSeed(
            1,
            'assign_card',
            'IGNORED',
            'O cartão já está assim.',
          ),
        ],
      }),
      automationExecutionSeed({
        eventId: 'evt-falhou',
        status: 'RAN',
        actions: [
          actionResultSeed(
            0,
            'move_card',
            'FAILED',
            'O cartão recebeu outras mudanças ao ser movido.',
          ),
          actionResultSeed(1, 'add_label', 'SKIPPED', 'Ação anterior falhou.'),
        ],
      }),
      automationExecutionSeed({
        eventId: 'evt-corte',
        status: 'SKIPPED',
        eventType: 'run.closed',
        reason: 'automation_chain_limit',
      }),
      automationExecutionSeed({
        eventId: 'evt-condicao',
        status: 'FAILED',
        reason: 'condition_failed',
      }),
    ]);

    const dialog = await openHistory(page);

    await expect(dialog.getByText(/Situação: Rodou/).first()).toBeVisible();
    await expect(dialog.getByText('Mover cartão: Aplicada')).toBeVisible();
    await expect(
      dialog.getByText('Atribuir cartão: Ignorada (O cartão já está assim.)'),
    ).toBeVisible();
    await expect(
      dialog.getByText(
        'Mover cartão: Falhou (O cartão recebeu outras mudanças ao ser movido.)',
      ),
    ).toBeVisible();
    await expect(dialog.getByText('Etiquetar cartão: Pulada')).toBeVisible();
    await expect(
      dialog.getByText(/Situação: Não rodou · Parou no limite de encadeamento/),
    ).toBeVisible();
    await expect(dialog.getByText(/Processo encerrado/)).toBeVisible();
    await expect(
      dialog.getByText(/Situação: Falhou · A condição não pôde ser calculada/),
    ).toBeVisible();
  });

  test('carrega as execuções seguintes pelo cursor e some com o botão na última página', async ({
    page,
    board,
  }) => {
    board.saveAutomation(
      automationSeed({ boardId: MAIN_BOARD_ID, id: AUTOMATION_ID, name: NAME }),
    );
    const executions = Array.from({ length: 7 }, (_, index) =>
      automationExecutionSeed({
        eventId: `evt-${index + 1}`,
        status: 'RAN',
        actions: [actionResultSeed(0, 'move_card', 'APPLIED')],
      }),
    );
    board.seedAutomationExecutions(AUTOMATION_ID, executions);

    const dialog = await openHistory(page);
    await expect(dialog.getByText(/Situação: Rodou/)).toHaveCount(5);

    await dialog.getByRole('button', { name: 'Carregar mais' }).click();

    await expect(dialog.getByText(/Situação: Rodou/)).toHaveCount(7);
    await expect(
      dialog.getByRole('button', { name: 'Carregar mais' }),
    ).toHaveCount(0);
  });

  test('uma automação que ainda não rodou mostra o estado vazio', async ({
    page,
    board,
  }) => {
    board.saveAutomation(
      automationSeed({ boardId: MAIN_BOARD_ID, id: AUTOMATION_ID, name: NAME }),
    );

    const dialog = await openHistory(page);

    await expect(
      dialog.getByText('Esta automação ainda não rodou.'),
    ).toBeVisible();
  });
});
