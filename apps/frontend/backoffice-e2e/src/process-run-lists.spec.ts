import { expect, type Locator, type Page } from '@playwright/test';
import { closeCard, openBoard, openCard } from './support/board-screen';
import { boardOf } from './support/board-service/baseline';
import { savedProcessStatus } from './support/board-setup';
import { startProcess } from './support/card-process-screen';
import { test } from './support/mock-test';
import {
  PURCHASE_PROCESS,
  purchaseDefinition,
} from './support/process-documents';
import { expectCurrentStep } from './support/run-diagram-screen';
import { menuLink, openByMenu, sideMenu } from './support/side-menu';

const CARD = 'Item 4';
const CARD_ID = 'item-4';
const CARD_LINK = 'QD-4 Item 4';
const RUNS_COLUMNS = [
  'Processo',
  'Card',
  'Quadro',
  'Etapa atual',
  'Progresso',
  'Início',
  'Diagrama',
];

function runsTable(page: Page): Locator {
  return page.getByRole('table', { name: 'Execuções em andamento' });
}

/** WHY: o painel do card aberto antes continua montado, escondido, com o próprio campo "Responsável". */
function taskFilters(page: Page): Locator {
  return page.getByRole('group', { name: 'Filtrar as tarefas' });
}

test.describe('processos: lista de execuções em andamento', () => {
  test.beforeEach(async ({ mock }) => {
    await mock.seedDefinition(purchaseDefinition());
  });

  test('a lista de execuções aberta pelo menu leva ao diagrama e ao card de cada linha', async ({
    page,
    board,
  }) => {
    await openBoard(page);
    await startProcess({
      page,
      cardTitle: CARD,
      processName: PURCHASE_PROCESS,
    });
    await expect
      .poll(() => savedProcessStatus({ board, cardId: CARD_ID }))
      .toBe('running');

    await openByMenu({ page, group: 'Processos', item: 'Execuções' });
    await expect(
      page.getByRole('heading', { level: 1, name: 'Execuções' }),
    ).toBeVisible();
    const table = runsTable(page);
    await expect(table.getByRole('columnheader')).toHaveText(RUNS_COLUMNS);
    const row = table.getByRole('row').filter({ hasText: CARD_LINK });
    await expect(row.getByRole('rowheader')).toHaveText(
      `${PURCHASE_PROCESS} Versão 1`,
    );
    await expect(row).toContainText('Quadro principal');
    await expect(
      row.getByRole('listitem').filter({ hasText: 'Preencher o pedido' }),
    ).toBeVisible();
    await expect(row).toContainText(/0 de \d+ etapas/);

    await row
      .getByRole('link', { name: `Ver diagrama de ${CARD_LINK}` })
      .click();
    await expect(
      page.getByRole('heading', { level: 1, name: 'Execução do processo' }),
    ).toBeVisible();
    await expectCurrentStep({ page, step: 'Preencher o pedido' });
    await expect(menuLink(page, 'Execuções')).toHaveAttribute(
      'aria-current',
      'page',
    );

    await page.getByRole('link', { name: 'Todas as execuções' }).click();
    await expect(
      page.getByRole('heading', { level: 1, name: 'Execuções' }),
    ).toBeFocused();
    const card = runsTable(page).getByRole('link', {
      name: CARD_LINK,
      exact: true,
    });
    await expect(card).toHaveAttribute(
      'href',
      '/quadro?quadro=board-1&card=QD-4',
    );
    await card.click();
    await expect(
      page
        .getByRole('dialog', { name: 'Detalhes do card' })
        .getByLabel('Título'),
    ).toHaveValue(CARD);
  });
});

test.describe('processos: card aberto pela lista de execuções', () => {
  test.beforeEach(async ({ mock }) => {
    await mock.seedDefinition(purchaseDefinition());
  });

  test('da lista de execuções, o link do card abre o quadro dele, mesmo com outro quadro e outro card abertos antes', async ({
    page,
    board,
  }) => {
    board.seedBoard(
      boardOf({
        id: 'board-2',
        name: 'Pessoas',
        lanes: [{ id: 'todo', name: 'A fazer', cards: ['Admissão da Marina'] }],
      }),
    );
    await openBoard(page);
    await startProcess({
      page,
      cardTitle: CARD,
      processName: PURCHASE_PROCESS,
    });
    await expect
      .poll(() => savedProcessStatus({ board, cardId: CARD_ID }))
      .toBe('running');
    await closeCard(page);
    await page
      .getByLabel('Quadro', { exact: true })
      .selectOption({ label: 'Pessoas' });
    await openCard(page, 'Admissão da Marina');

    await openByMenu({ page, group: 'Processos', item: 'Execuções' });
    await runsTable(page)
      .getByRole('link', { name: CARD_LINK, exact: true })
      .click();

    await expect(page).toHaveURL(/\/quadro\?quadro=board-1&card=QD-4$/);
    await expect(page.getByLabel('Quadro', { exact: true })).toHaveValue(
      'board-1',
    );
    const details = page.getByRole('dialog', { name: 'Detalhes do card' });
    await expect(details.getByLabel('Título')).toHaveValue(CARD);
  });
});

test.describe('processos: caixa de tarefas', () => {
  test.beforeEach(async ({ mock }) => {
    await mock.seedDefinition(purchaseDefinition());
  });

  test('a caixa de tarefas lista a etapa que espera uma pessoa, filtra e leva ao card', async ({
    page,
    board,
  }) => {
    await openBoard(page);
    await startProcess({
      page,
      cardTitle: CARD,
      processName: PURCHASE_PROCESS,
    });
    await expect
      .poll(() => savedProcessStatus({ board, cardId: CARD_ID }))
      .toBe('running');

    await openByMenu({ page, group: 'Processos', item: 'Tarefas' });
    await expect(
      page.getByRole('heading', { level: 1, name: 'Tarefas' }),
    ).toBeVisible();
    const table = page.getByRole('table', { name: 'Tarefas esperando ação' });
    const row = table.getByRole('row').filter({ hasText: CARD_LINK });
    await expect(row.getByRole('rowheader')).toContainText(
      'Preencher o pedido',
    );
    await expect(row).toContainText(`${PURCHASE_PROCESS} Versão 1`);
    await expect(row).toContainText('Quadro principal');

    const filters = taskFilters(page);
    await filters
      .getByLabel('Responsável')
      .selectOption({ label: 'Sem responsável' });
    await expect(row).toBeVisible();
    await filters.getByRole('checkbox', { name: 'Só atrasadas' }).check();
    await expect(
      page.getByText('Nenhuma tarefa passa nos filtros escolhidos.'),
    ).toBeVisible();
    await page.getByRole('button', { name: 'Limpar filtros' }).click();

    await row.getByRole('link', { name: CARD_LINK, exact: true }).click();
    await expect(
      page
        .getByRole('dialog', { name: 'Detalhes do card' })
        .getByLabel('Título'),
    ).toHaveValue(CARD);
  });
});

test.describe('processos: lista de execuções vazia ou com falha', () => {
  test('sem processo em andamento, orienta a começar pelo quadro', async ({
    page,
  }) => {
    await page.goto('/');
    await openByMenu({ page, group: 'Processos', item: 'Execuções' });

    await expect(
      page.getByText('Nenhuma execução em andamento.'),
    ).toBeVisible();
    await expect(
      page.getByText(
        'Para começar uma, abra um card do quadro e inicie um processo nele.',
      ),
    ).toBeVisible();
    await expect(
      page.getByRole('link', { name: 'Ir para o quadro' }),
    ).toHaveAttribute('href', '/quadro');
    await expect(runsTable(page)).toHaveCount(0);
    await expect(
      sideMenu(page).getByRole('link', { name: 'Execuções' }),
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
      page.getByText('Nenhuma execução em andamento.'),
    ).toBeVisible();
  });
});
