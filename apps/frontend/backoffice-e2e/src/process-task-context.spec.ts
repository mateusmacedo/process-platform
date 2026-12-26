import { expect, type Locator, type Page } from '@playwright/test';

import { openBoard } from './support/board-screen';
import { seedBinding } from './support/board-setup';
import {
  decisionDialog,
  openCardProcess,
  openStepDecision,
} from './support/card-process-screen';
import type { ProcessRuns } from './support/execution/process-runs';
import { purchaseProcess } from './support/process-documents';
import { completePurchaseRequest } from './support/purchase-flow';
import { BOARD_PERMISSIONS, memberSession, test } from './support/session-test';
import {
  giveTaskContext,
  type TaskContext,
} from './support/task-service/task-context';

const PROCESS_ID = 'process-purchase';
const CARD = 'Item 4';
const CARD_ID = 'item-4';
const REQUEST = 'Preencher o pedido';
const APPROVAL = 'Aprovar a compra';
const SUBJECT = 'Compra de Notebook';
const INSTRUCTIONS = 'Confira o orçamento do mês.';
const VERDICT = 'Cabe no orçamento.';
const OMITTED = '3 campos ficaram de fora porque os dados passaram do limite.';
const SEE_ALL = 'Veja todos na execução';
const DATA_FAILURE = 'Os dados do processo não carregaram.';
const NO_DATA = 'Esta tarefa não traz dados do processo.';

/** Quem decide tarefas sem poder abrir a execução (`executions:read`). */
const DECIDER = memberSession({
  person: { personId: 'person-bruno', name: 'Bruno Lima' },
  permissions: [...BOARD_PERMISSIONS, 'tasks:read', 'tasks:complete'],
});

/** Começa a execução já na aprovação, com o que o pedido deixou, e diz com que contexto a tarefa abriu. */
function startAtApproval(runs: ProcessRuns, context: TaskContext): string {
  runs.script({
    processId: PROCESS_ID,
    stops: [
      [
        {
          step: 'approve',
          passedThrough: {
            request: { values: { item: 'Notebook', valor: 2500 } },
          },
        },
      ],
    ],
  });
  runs.startOnCard({ cardId: CARD_ID, bindingKey: PROCESS_ID });
  const taskId = runs.taskIdOf({ cardId: CARD_ID, stepName: APPROVAL });
  giveTaskContext({ world: runs.world, taskId, context });
  return taskId;
}

/** Abre a decisão da tarefa pela caixa, pelo assunto dela. */
async function openFromInbox(page: Page, subject: string): Promise<Locator> {
  await page.goto('/processos/tarefas');
  await page.getByRole('button', { name: `Decidir: ${subject}` }).click();
  const dialog = decisionDialog({ page, stepName: subject });
  await expect(dialog).toBeVisible();
  return dialog;
}

function processData(dialog: Locator): Locator {
  return dialog.getByRole('region', { name: 'Dados do processo' });
}

async function writeVerdict(dialog: Locator): Promise<void> {
  await dialog.getByLabel('Caminho').selectOption({ label: 'Aprovado' });
  await dialog.getByLabel('Parecer').fill(VERDICT);
}

async function decide(dialog: Locator): Promise<void> {
  await dialog.getByRole('button', { name: 'Seguir pelo caminho' }).click();
  await expect(dialog).toBeHidden();
}

interface BrokenDetail {
  /** O detalhe volta a responder como o serviço. */
  readonly recover: () => void;
}

/** Só o detalhe da tarefa falha; a lista e os comandos seguem respondendo. */
async function breakTaskDetail(
  page: Page,
  taskId: string,
): Promise<BrokenDetail> {
  let broken = true;
  await page.route(`**/tasks/${taskId}`, (route) => {
    if (!broken) {
      return route.fallback();
    }
    const error = {
      code: 'internal',
      message: 'Erro interno',
      requestId: 'e2e',
    };
    return route.fulfill({ status: 500, json: { error } });
  });
  return {
    recover: () => {
      broken = false;
    },
  };
}

test.describe('Contexto na decisão da tarefa', () => {
  test.beforeEach(({ board, processes }) => {
    processes.seed(purchaseProcess());
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: PROCESS_ID },
    });
  });

  test('a aprovação aberta no cartão mostra as instruções e o que foi pedido, e a decisão segue dali', async ({
    page,
    runs,
  }) => {
    runs.startOnCard({ cardId: CARD_ID, bindingKey: PROCESS_ID });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await completePurchaseRequest({ page, section });

    const dialog = await openStepDecision({
      page,
      section,
      stepName: APPROVAL,
    });

    await expect(dialog).toContainText(INSTRUCTIONS);
    const data = processData(dialog);
    await expect(
      data.getByRole('button', { name: REQUEST, exact: true }),
    ).toHaveAttribute('aria-expanded', 'true');
    for (const value of ['Notebook', '2500', '01/12/2026', 'Site', 'Sim']) {
      await expect(data.getByText(value, { exact: true })).toBeVisible();
    }

    await writeVerdict(dialog);
    await decide(dialog);
  });

  test('a caixa mostra o assunto e a etapa, e a janela conta os campos cortados e leva à execução', async ({
    page,
    runs,
  }) => {
    const taskId = startAtApproval(runs, {
      subject: SUBJECT,
      omittedFields: 3,
    });
    const { runId } = runs.taskById(taskId);

    const dialog = await openFromInbox(page, SUBJECT);

    await expect(dialog).toContainText(`Etapa: ${APPROVAL}`);
    const data = processData(dialog);
    await expect(data.getByText('Notebook', { exact: true })).toBeVisible();
    await expect(data).toContainText(OMITTED);
    const link = data.getByRole('link', { name: SEE_ALL });
    await expect(link).toHaveAttribute('href', /^\/processos\/execucao\?/);
    await expect(link).toHaveAttribute(
      'href',
      new RegExp(encodeURIComponent(runId)),
    );

    await dialog.getByRole('button', { name: 'Cancelar' }).click();
    const row = page.getByRole('row').filter({ hasText: SUBJECT });
    await expect(row.getByRole('rowheader')).toContainText(APPROVAL);
  });

  test('quem não pode ver a execução vê os dados e a contagem, sem o link', async ({
    page,
    runs,
    signIn,
  }) => {
    await signIn(DECIDER);
    startAtApproval(runs, { omittedFields: 3 });

    const dialog = await openFromInbox(page, APPROVAL);

    const data = processData(dialog);
    await expect(data.getByText('Notebook', { exact: true })).toBeVisible();
    await expect(data).toContainText(OMITTED);
    await expect(data.getByRole('link')).toHaveCount(0);
  });

  test('a falha dos dados não impede a decisão', async ({ page, runs }) => {
    const taskId = startAtApproval(runs, {});
    await breakTaskDetail(page, taskId);

    const dialog = await openFromInbox(page, APPROVAL);
    await expect(processData(dialog)).toContainText(DATA_FAILURE);

    await writeVerdict(dialog);
    await decide(dialog);

    expect(runs.taskById(taskId).state).toBe('decided');
  });

  test('tentar de novo traz os dados sem perder o que a pessoa já escreveu', async ({
    page,
    runs,
  }) => {
    const taskId = startAtApproval(runs, {});
    const detail = await breakTaskDetail(page, taskId);
    const dialog = await openFromInbox(page, APPROVAL);
    const data = processData(dialog);
    await expect(data).toContainText(DATA_FAILURE);
    await writeVerdict(dialog);

    detail.recover();
    await data
      .getByRole('button', { name: 'Tentar carregar os dados de novo' })
      .click();

    await expect(data.getByText('Notebook', { exact: true })).toBeVisible();
    await expect(data).not.toContainText(DATA_FAILURE);
    await expect(dialog.getByLabel('Parecer')).toHaveValue(VERDICT);
  });

  test('a tarefa antiga, sem instruções nem dados, continua podendo ser decidida', async ({
    page,
    runs,
  }) => {
    startAtApproval(runs, { legacy: true });

    const dialog = await openFromInbox(page, APPROVAL);

    await expect(processData(dialog)).toContainText(NO_DATA);
    await expect(dialog).not.toContainText(INSTRUCTIONS);
    await writeVerdict(dialog);
    await decide(dialog);
  });
});
