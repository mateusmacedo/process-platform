import { expect, type Locator, type Page } from '@playwright/test';

import { openBoard, openCard } from './support/board-screen';
import { boardOf } from './support/board-service/baseline';
import { seedBinding } from './support/board-setup';
import {
  EXAMPLE_PROCESS,
  MAIN_PROCESS_ID,
  PURCHASE_PROCESS,
  purchaseProcess,
} from './support/process-documents';
import { expectCurrentStep } from './support/run-diagram-screen';
import { test } from './support/session-test';
import { menuLink, openByMenu, sideMenu } from './support/side-menu';
import { inWorkspace } from './support/workspaces';

const CARD = 'Item 4';
const CARD_ID = 'item-4';
const CARD_LINK = 'QD-4 Item 4';
const PURCHASE_ID = 'process-purchase';
const PURCHASE_RUN = `${PURCHASE_PROCESS}, versão 1`;
const RUNS_COLUMNS = [
  'Processo',
  'Situação',
  'Cartão',
  'Quadro',
  'Iniciada em',
  'Ações',
];

function runsTable(page: Page): Locator {
  return page.getByRole('table', { name: 'Execuções de processo' });
}

function runsHeading(page: Page): Locator {
  return page.getByRole('heading', { level: 1, name: 'Execuções' });
}

test.describe('processos: lista de execuções', () => {
  test.beforeEach(({ board, processes }) => {
    processes.seed(purchaseProcess());
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: PURCHASE_ID },
    });
  });

  test('a lista aberta pelo menu filtra pela situação e leva ao diagrama e ao card de cada linha', async ({
    page,
    board,
    runs,
  }) => {
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: MAIN_PROCESS_ID },
    });
    runs.script({ processId: MAIN_PROCESS_ID, stops: [] });
    runs.startOnCard({ cardId: 'item-1', bindingKey: MAIN_PROCESS_ID });
    runs.startOnCard({ cardId: CARD_ID, bindingKey: PURCHASE_ID });
    await page.goto('/');

    await openByMenu({ page, group: 'Processos', item: 'Execuções' });
    await expect(runsHeading(page)).toBeVisible();
    await expect(page.getByLabel('Situação')).toHaveValue('active');
    const table = runsTable(page);
    await expect(table.getByRole('columnheader')).toHaveText(RUNS_COLUMNS);
    const row = table.getByRole('row').filter({ hasText: CARD_LINK });
    await expect(row).toContainText(PURCHASE_RUN);
    await expect(row).toContainText('Em andamento');
    await expect(row).toContainText('Quadro principal');
    await expect(table.getByRole('row')).toHaveCount(2);

    await page.getByLabel('Situação').selectOption({ label: 'Todas' });
    await expect(table.getByRole('row')).toHaveCount(3);
    await expect(
      table.getByRole('row').filter({ hasText: 'QD-1 Item 1' }),
    ).toContainText(`${EXAMPLE_PROCESS}, versão 1`);
    await expect(
      table.getByRole('row').filter({ hasText: 'QD-1 Item 1' }),
    ).toContainText('Concluída: Concluído');

    await row
      .getByRole('link', {
        name: `Ver o diagrama da execução de ${PURCHASE_RUN}`,
      })
      .click();
    await expect(
      page.getByRole('heading', { level: 1, name: 'Execução do processo' }),
    ).toBeVisible();
    await expectCurrentStep({ page, step: 'Preencher o pedido' });
    await expect(menuLink(page, 'Execuções', true)).toHaveAttribute(
      'aria-current',
      'page',
    );

    await page.getByRole('link', { name: 'Todas as execuções' }).click();
    await expect(runsHeading(page)).toBeFocused();
    const cardLink = runsTable(page).getByRole('link', {
      name: CARD_LINK,
      exact: true,
    });
    await expect(cardLink).toHaveAttribute(
      'href',
      inWorkspace('/quadro?quadro=board-1&card=QD-4'),
    );
    await cardLink.click();
    await expect(
      page
        .getByRole('dialog', { name: 'Detalhes do card' })
        .getByLabel('Título'),
    ).toHaveValue(CARD);
  });

  test('da lista, o link do card abre o quadro dele, mesmo com outro quadro e outro card abertos antes', async ({
    page,
    board,
    runs,
  }) => {
    board.seedBoard(
      boardOf({
        id: 'board-2',
        name: 'Pessoas',
        lanes: [{ id: 'todo', name: 'A fazer', cards: ['Admissão da Marina'] }],
      }),
    );
    runs.startOnCard({ cardId: CARD_ID, bindingKey: PURCHASE_ID });
    await openBoard(page);
    await page
      .getByLabel('Quadro', { exact: true })
      .selectOption({ label: 'Pessoas' });
    await openCard(page, 'Admissão da Marina');

    await openByMenu({ page, group: 'Processos', item: 'Execuções' });
    await runsTable(page)
      .getByRole('link', { name: CARD_LINK, exact: true })
      .click();

    await expect(page).toHaveURL(
      inWorkspace('/quadro?quadro=board-1&card=QD-4'),
    );
    await expect(page.getByLabel('Quadro', { exact: true })).toHaveValue(
      'board-1',
    );
    const details = page.getByRole('dialog', { name: 'Detalhes do card' });
    await expect(details.getByLabel('Título')).toHaveValue(CARD);
  });
});

test.describe('processos: lista de execuções vazia ou com falha', () => {
  test('sem execução na situação escolhida, orienta a começar pelo quadro', async ({
    page,
  }) => {
    await page.goto('/');
    await openByMenu({ page, group: 'Processos', item: 'Execuções' });

    await expect(
      page.getByText('Nenhuma execução com esta situação.'),
    ).toBeVisible();
    await expect(
      page.getByText(
        'Uma execução começa quando um cartão entra na coluna de início de um vínculo ou quando alguém inicia um processo no cartão.',
      ),
    ).toBeVisible();
    await expect(
      page.getByRole('link', { name: 'Ir para o quadro' }),
    ).toHaveAttribute('href', inWorkspace('/quadro'));
    await expect(runsTable(page)).toHaveCount(0);
    await expect(
      sideMenu(page).getByRole('link', { name: 'Execuções', exact: true }),
    ).toHaveAttribute('aria-current', 'page');
  });

  test('avisa a falha da leitura e mostra a lista com "Tentar de novo"', async ({
    page,
    mockScenario,
  }) => {
    await mockScenario.start('error');
    await page.goto('/processos/execucao');
    const failure = page
      .getByRole('alert')
      .filter({ hasText: 'Não foi possível carregar as execuções.' });
    await expect(failure).toContainText(
      'O servidor encontrou um problema. Tente de novo em instantes.',
    );

    await mockScenario.stop();
    await failure.getByRole('button', { name: 'Tentar de novo' }).click();

    await expect(failure).toHaveCount(0);
    await expect(
      page.getByText('Nenhuma execução com esta situação.'),
    ).toBeVisible();
  });
});
