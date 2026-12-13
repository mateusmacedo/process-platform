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
  EXPIRY_PROCESS_ID,
  expiryProcess,
  REVIEW_ID,
  REVIEW_STEP,
} from './support/process-expiry';
import {
  EVENT_ID,
  EVENT_STEP,
  PAYMENT_EVENT,
  WAITS_PROCESS_ID,
  waitsProcess,
} from './support/process-waits';
import { expectCurrentStep, runDiagram } from './support/run-diagram-screen';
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

  test('sem executions:manage, a etapa que espera um sinal só informa o evento, sem "Registrar sinal"', async ({
    page,
    signIn,
    board,
    processes,
    runs,
  }) => {
    processes.seed(waitsProcess());
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: WAITS_PROCESS_ID },
    });
    runs.script({
      processId: WAITS_PROCESS_ID,
      stops: [[{ step: EVENT_ID, wait: { kind: 'signal' } }]],
    });
    const runId = runs.startOnCard({
      cardId: CARD_ID,
      bindingKey: WAITS_PROCESS_ID,
    });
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
    await expect(situationTitle(section, 'Aguardando um sinal')).toBeVisible();
    await expect(section).toContainText(
      'Quem pode gerir execuções neste espaço registra o sinal da etapa.',
    );
    await expect(runStep({ section, name: EVENT_STEP })).toContainText(
      `Espera o evento "${PAYMENT_EVENT}".`,
    );
    await expect(
      section.getByRole('button', { name: 'Registrar sinal' }),
    ).toHaveCount(0);

    await page.goto(`/processos/execucao?run=${runId}`);
    await expectCurrentStep({ page, step: EVENT_STEP });
    await runDiagram(page)
      .getByLabel(new RegExp(`${EVENT_STEP}.*, etapa atual$`))
      .click();
    const signals = page
      .getByRole('complementary', { name: EVENT_STEP })
      .getByRole('region', { name: 'Sinal' });
    await expect(signals).toContainText(`Espera o evento "${PAYMENT_EVENT}".`);
    await expect(
      signals.getByRole('button', { name: 'Registrar sinal' }),
    ).toHaveCount(0);
  });

  test('sem executions:manage, a lista de intervenções aparece sem o "Resolver"', async ({
    page,
    signIn,
    board,
    processes,
    runs,
  }) => {
    processes.seed(expiryProcess());
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: EXPIRY_PROCESS_ID },
    });
    runs.script({ processId: EXPIRY_PROCESS_ID, stops: [[REVIEW_ID]] });
    runs.startOnCard({ cardId: CARD_ID, bindingKey: EXPIRY_PROCESS_ID });
    runs.expire(runs.taskIdOf({ cardId: CARD_ID, stepName: REVIEW_STEP }));
    await signIn(memberWith([...BOARD_PERMISSIONS, 'executions:read']));

    await page.goto('/processos/intervencoes');

    const row = page
      .getByRole('table', { name: 'Intervenções abertas' })
      .getByRole('row')
      .filter({ hasText: REVIEW_STEP });
    await expect(row).toContainText('O prazo da tarefa venceu sem decisão.');
    await expect(
      page.getByText(
        'Resolver uma intervenção pede a permissão de gerir execuções neste espaço.',
      ),
    ).toBeVisible();
    await expect(
      page.getByRole('button', { name: /Resolver a intervenção/ }),
    ).toHaveCount(0);
  });

  test('sem executions:read, a rota "Intervenções" leva para a página sem acesso', async ({
    page,
    signIn,
  }) => {
    await signIn(memberWith([...BOARD_PERMISSIONS, 'tasks:read']));

    await page.goto('/processos/intervencoes');

    await expectNoAccess(page);
  });
});
