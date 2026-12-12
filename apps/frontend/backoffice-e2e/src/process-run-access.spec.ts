import { expect, type Page } from '@playwright/test';

import { closeCard, openBoard } from './support/board-screen';
import { seedBinding } from './support/board-setup';
import {
  openCardProcess,
  runStep,
  situationTitle,
} from './support/card-process-screen';
import { MAIN_PROCESS_ID } from './support/process-documents';
import {
  type BffSessionBody,
  BOARD_PERMISSIONS,
  E2E_WORKSPACE,
  test,
} from './support/session-test';
import { sideMenu } from './support/side-menu';

const CARD = 'Item 4';
const CARD_ID = 'item-4';
const STEP = 'Primeira etapa';

function memberWith(permissions: readonly string[]): BffSessionBody {
  return {
    user: { displayName: 'Bruno Lima', personId: 'person-bruno' },
    platformAdmin: false,
    workspaces: [{ ...E2E_WORKSPACE, permissions }],
  };
}

async function expectNoAccess(page: Page): Promise<void> {
  await expect(page).toHaveURL(/\/sem-acesso/);
  await expect(
    page.getByRole('heading', {
      name: 'Esta área não está liberada para você',
    }),
  ).toBeVisible();
}

test.describe('processos: permissões das tarefas e das execuções', () => {
  test.beforeEach(({ board }) => {
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: MAIN_PROCESS_ID },
    });
  });

  test('sem tasks:read no workspace ativo, a rota "Minhas tarefas" leva para a página sem acesso', async ({
    page,
    signIn,
  }) => {
    await signIn(memberWith([...BOARD_PERMISSIONS, 'executions:read']));

    await page.goto('/processos/tarefas');

    await expectNoAccess(page);
    await expect(
      sideMenu(page).getByRole('link', { name: 'Minhas tarefas' }),
    ).toHaveCount(0);
  });

  test('sem executions:read no workspace ativo, a rota "Execuções" leva para a página sem acesso, e o card não mostra o processo', async ({
    page,
    signIn,
    runs,
  }) => {
    runs.startOnCard({ cardId: CARD_ID, bindingKey: MAIN_PROCESS_ID });
    await signIn(memberWith([...BOARD_PERMISSIONS, 'tasks:read']));

    await page.goto('/processos/execucao');
    await expectNoAccess(page);

    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await expect(section).toContainText(
      'Ver o processo do cartão pede a permissão de ver execuções neste espaço.',
    );
    await expect(runStep({ section, name: STEP })).toHaveCount(0);
  });

  test('só com tasks:read, a tela "Minhas tarefas" lista a etapa sem "Decidir"', async ({
    page,
    signIn,
    runs,
  }) => {
    runs.startOnCard({ cardId: CARD_ID, bindingKey: MAIN_PROCESS_ID });
    await signIn(memberWith([...BOARD_PERMISSIONS, 'tasks:read']));

    await page.goto('/processos/tarefas');

    const table = page.getByRole('table', {
      name: 'Minhas tarefas',
    });
    await expect(table.getByRole('rowheader')).toHaveText([STEP]);
    await expect(
      table.getByRole('columnheader', { name: 'Ações' }),
    ).toHaveCount(0);
    await expect(
      table.getByRole('button', { name: `Decidir: ${STEP}` }),
    ).toHaveCount(0);
  });

  test('sem executions:start nem executions:manage, o card mostra a etapa sem iniciar, pausar nem cancelar', async ({
    page,
    signIn,
    runs,
  }) => {
    runs.startOnCard({ cardId: CARD_ID, bindingKey: MAIN_PROCESS_ID });
    await signIn(
      memberWith([
        ...BOARD_PERMISSIONS,
        'tasks:read',
        'tasks:complete',
        'executions:read',
      ]),
    );
    await openBoard(page);

    const section = await openCardProcess({ page, cardTitle: CARD });
    await expect(
      situationTitle(section, 'Aguardando sua decisão'),
    ).toBeVisible();
    await expect(
      runStep({ section, name: STEP }).getByRole('button', {
        name: 'Decidir a etapa',
      }),
    ).toBeVisible();
    await expect(
      section.getByRole('button', { name: 'Pausar processo' }),
    ).toHaveCount(0);
    await expect(
      section.getByRole('button', { name: 'Cancelar processo' }),
    ).toHaveCount(0);

    await closeCard(page);
    const idle = await openCardProcess({ page, cardTitle: 'Item 3' });
    await expect(situationTitle(idle, 'Movimento salvo')).toBeVisible();
    await expect(
      idle.getByRole('button', { name: 'Iniciar processo' }),
    ).toHaveCount(0);
  });
});
