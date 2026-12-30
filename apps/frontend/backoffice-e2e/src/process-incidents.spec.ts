import { expect, type Page, type Request } from '@playwright/test';

import { openBoard } from './support/board-screen';
import {
  BUYERS_ROLE,
  E2E_PERSON,
  MAIN_BOARD_ID,
  MAIN_BOARD_NAME,
} from './support/board-service/baseline';
import { seedBinding } from './support/board-setup';
import {
  openCardProcess,
  runStep,
  situationTitle,
} from './support/card-process-screen';
import { ERP_CONNECTION } from './support/connection-seeds';
import type { ScriptStop } from './support/execution/run-scripts';
import {
  initialProcess,
  MAIN_PROCESS_ID,
  withMilestone,
} from './support/process-documents';
import {
  APPROVE_ID,
  APPROVE_STEP,
  CONCLUDE_ID,
  CONCLUDE_STEP,
  CONDITIONAL_REFUND_FIELDS,
  EXPIRY_PROCESS_ID,
  expiryProcess,
  PROTOCOL_LABEL,
  RECEIPT_LABEL,
  RECEIPT_REFUND_FIELDS,
  REFUND_ID,
  REFUND_IN_CASH,
  REFUND_KIND_LABEL,
  REFUND_ON_CARD,
  REFUND_STEP,
  REVIEW_ID,
  REVIEW_STEP,
} from './support/process-expiry';
import {
  type BffSessionBody,
  E2E_WORKSPACE,
  memberSession,
  type SessionFixtures,
  SIGNED_IN_ADMIN,
  test,
} from './support/session-test';
import { openByMenu } from './support/side-menu';
import { inWorkspace } from './support/workspaces';

const WAITING_ID = 'order-1';
const WAITING = 'Pedido 1';
const EXPIRING_ID = 'order-2';
const EXPIRING = 'Pedido 2';
const REVIEW_LANE_ID = 'review';
const MILESTONE = 'Análise';
const FIRST_STEP = 'Primeira etapa';
const INCIDENTS_ADDRESS = '/processos/intervencoes';
const TASK_CAUSE = 'O prazo da tarefa venceu sem decisão.';
const CAPACITY_CAUSE =
  'O prazo da espera por vaga venceu e a coluna do marco continuou cheia.';
const ACCEPTED =
  'Resolução registrada. A etapa segue quando o processo aplicar a resolução; a lista lê de novo ao voltar para a aba.';
const ALREADY_RESOLVED =
  'Esta intervenção já foi resolvida. Atualize a tela para ver a situação atual.';
const EMPTY = 'Nenhuma intervenção aberta.';
const MISSING_EXIT = 'Escolha o caminho por onde o processo segue.';
const PROTOCOL = '2026-0042';
const PROTOCOL_REFUSED = 'Protocolo não encontrado.';
const REASON = 'API fora do contrato, conferido no sistema de origem';

/** Quem resolve intervenções sem administrar a plataforma, que passaria por qualquer permissão. */
function operator(...extra: readonly string[]): BffSessionBody {
  const [workspace] = SIGNED_IN_ADMIN.workspaces;
  return memberSession({
    person: E2E_PERSON,
    permissions: [...(workspace?.permissions ?? []), ...extra],
  });
}

type Fixtures = Pick<SessionFixtures, 'board' | 'processes' | 'runs'>;

/** "Em análise" cheia pelo limite rígido de um cartão, e dois cartões em "A fazer": o da espera por vaga e o do prazo. */
function seedIncidentBoard({ board }: Pick<Fixtures, 'board'>): void {
  board.seedBoard({
    id: MAIN_BOARD_ID,
    name: MAIN_BOARD_NAME,
    codePrefix: 'QD',
    columns: [
      {
        id: 'todo',
        name: 'A fazer',
        cards: [
          { id: WAITING_ID, title: WAITING },
          { id: EXPIRING_ID, title: EXPIRING },
        ],
      },
      {
        id: REVIEW_LANE_ID,
        name: 'Em análise',
        wip: { limit: 1, strict: true },
        cards: [{ id: 'holder', title: 'Ocupante' }],
      },
      { id: 'done', name: 'Concluído' },
    ],
  });
}

interface ExpiredTask {
  readonly stops: readonly ScriptStop[];
  /** A etapa cuja tarefa vence, a primeira parada do roteiro. */
  readonly stepName: string;
  /** Os campos do estorno, quando não são os do desenho comum. */
  readonly refundFields?: readonly object[];
}

/** O "Pedido 2" com o processo de prazo em `open-incident`, e a tarefa da etapa vencida: a intervenção `task-expired`. */
function expireTaskOfOrder(
  { board, processes, runs }: Fixtures,
  { stops, stepName, refundFields }: ExpiredTask,
): string {
  processes.seed(expiryProcess(refundFields));
  runs.script({ processId: EXPIRY_PROCESS_ID, stops });
  seedBinding({
    board,
    binding: { triggerColumnId: 'todo', processId: EXPIRY_PROCESS_ID },
  });
  const runId = runs.startOnCard({
    cardId: EXPIRING_ID,
    bindingKey: EXPIRY_PROCESS_ID,
  });
  runs.expire(runs.taskIdOf({ cardId: EXPIRING_ID, stepName }));
  return runId;
}

/** O "Pedido 1" esperando a vaga de "Em análise" no marco da "Primeira etapa", com o vínculo que espera a vaga. */
function startWaitingOrder({ board, processes, runs }: Fixtures): string {
  processes.seed(
    withMilestone({
      seed: initialProcess(),
      nodeId: 'task-1',
      milestone: MILESTONE,
    }),
  );
  runs.script({
    processId: MAIN_PROCESS_ID,
    stops: [[{ step: 'task-1', milestone: MILESTONE }], ['task-1']],
  });
  seedBinding({
    board,
    binding: {
      triggerColumnId: 'todo',
      processId: MAIN_PROCESS_ID,
      milestones: [{ milestone: MILESTONE, columnId: REVIEW_LANE_ID }],
      onAutomatedMoveAtCapacity: 'wait',
    },
  });
  return runs.startOnCard({ cardId: WAITING_ID, bindingKey: MAIN_PROCESS_ID });
}

/**
 * O prazo da espera do "Pedido 1" venceu: a intervenção `capacity-expired`. Depois do marco, o roteiro abre a "Primeira
 * etapa" de novo.
 */
function expireCapacityWaitOfOrder(fixtures: Fixtures): string {
  const runId = startWaitingOrder(fixtures);
  fixtures.runs.expireCapacityWait(WAITING_ID);
  return runId;
}

interface ResolutionTarget {
  readonly runId: string;
  readonly incidentId: string;
}

/** O pedido de resolução que vai para a execução e o incidente dados, pelo endereço (o número do incidente se repete entre execuções). */
function resolutionOf({
  runId,
  incidentId,
}: ResolutionTarget): (request: Request) => boolean {
  const path = `/runs/${runId}/incidents/${incidentId}/resolutions`;
  return (request) =>
    request.method() === 'POST' && request.url().endsWith(path);
}

function table(page: Page) {
  return page.getByRole('table', { name: 'Intervenções abertas' });
}

function resolveButton(page: Page, stepName: string) {
  return page.getByRole('button', {
    name: `Resolver a intervenção de ${stepName}`,
  });
}

/** Abre a tela "Intervenções" e a janela de resolver a etapa dada. */
async function openResolution(page: Page, stepName: string) {
  await page.goto(INCIDENTS_ADDRESS);
  await resolveButton(page, stepName).click();
  const dialog = page.getByRole('dialog', { name: `Resolver: ${stepName}` });
  await expect(dialog).toBeVisible();
  return dialog;
}

const TASK_STOPS: readonly ScriptStop[] = [[REVIEW_ID], [APPROVE_ID]];
const APPROVAL_STOPS: readonly ScriptStop[] = [[APPROVE_ID], [CONCLUDE_ID]];

test.beforeEach(({ board }) => {
  seedIncidentBoard({ board });
});

test.describe('processos: tela "Intervenções"', () => {
  test('o menu leva à tela, que lista cada origem com a etapa, a causa e o cartão', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const taskRunId = expireTaskOfOrder(
      { board, processes, runs },
      { stops: TASK_STOPS, stepName: REVIEW_STEP },
    );
    const capacityRunId = expireCapacityWaitOfOrder({ board, processes, runs });
    expect(runs.incidentIdOf({ runId: taskRunId, stepName: REVIEW_STEP })).toBe(
      runs.incidentIdOf({ runId: capacityRunId, stepName: FIRST_STEP }),
    );

    await page.goto('/processos/execucao');
    await openByMenu({ page, group: 'Processos', item: 'Intervenções' });

    await expect(page).toHaveURL(inWorkspace(INCIDENTS_ADDRESS));
    await expect(
      page.getByRole('heading', { level: 1, name: 'Intervenções' }),
    ).toBeVisible();
    const rows = table(page).getByRole('row');
    const expired = rows.filter({ hasText: REVIEW_STEP });
    await expect(expired).toContainText(TASK_CAUSE);
    await expect(expired).toContainText(EXPIRING);
    await expect(
      expired.getByRole('link', {
        name: `Ver o diagrama da execução de ${REVIEW_STEP}`,
      }),
    ).toBeVisible();
    const parked = rows.filter({ hasText: FIRST_STEP });
    await expect(parked).toContainText(CAPACITY_CAUSE);
    await expect(parked).toContainText(WAITING);
    await expect(resolveButton(page, REVIEW_STEP)).toBeVisible();
    await expect(resolveButton(page, FIRST_STEP)).toBeVisible();
  });

  test('dois incidentes com o mesmo número, de execuções diferentes, se resolvem cada um pelo próprio botão', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const taskRunId = expireTaskOfOrder(
      { board, processes, runs },
      { stops: TASK_STOPS, stepName: REVIEW_STEP },
    );
    const capacityRunId = expireCapacityWaitOfOrder({ board, processes, runs });
    const taskIncident = runs.incidentIdOf({
      runId: taskRunId,
      stepName: REVIEW_STEP,
    });
    const capacityIncident = runs.incidentIdOf({
      runId: capacityRunId,
      stepName: FIRST_STEP,
    });
    expect(taskIncident).toBe(capacityIncident);

    const first = await openResolution(page, REVIEW_STEP);
    const firstPost = page.waitForRequest(
      resolutionOf({ runId: taskRunId, incidentId: taskIncident }),
    );
    await first.getByRole('button', { name: 'Repetir etapa' }).click();

    await firstPost;
    await expect(page.getByText(ACCEPTED)).toBeVisible();
    await expect(
      table(page).getByRole('row').filter({ hasText: REVIEW_STEP }),
    ).toHaveCount(0);
    expect(
      runs.incidentById({ runId: taskRunId, incidentId: taskIncident }).state,
    ).toBe('resolved');
    expect(
      runs.incidentById({ runId: capacityRunId, incidentId: capacityIncident })
        .state,
    ).toBe('open');

    await resolveButton(page, FIRST_STEP).click();
    const second = page.getByRole('dialog', {
      name: `Resolver: ${FIRST_STEP}`,
    });
    const secondPost = page.waitForRequest(
      resolutionOf({ runId: capacityRunId, incidentId: capacityIncident }),
    );
    await second.getByRole('button', { name: 'Repetir etapa' }).click();

    await secondPost;
    await expect(page.getByText(EMPTY)).toBeVisible();
    expect(
      runs.incidentById({ runId: capacityRunId, incidentId: capacityIncident })
        .state,
    ).toBe('resolved');
  });

  test('sem nenhuma intervenção aberta, a tela mostra o vazio e leva às execuções', async ({
    page,
  }) => {
    await page.goto(INCIDENTS_ADDRESS);

    await expect(page.getByText(EMPTY)).toBeVisible();
    await expect(
      page.getByRole('link', { name: 'Ver as execuções' }),
    ).toHaveAttribute('href', inWorkspace('/processos/execucao'));
  });

  test('o cartão da etapa parada mostra "Precisa de intervenção" e leva à tela', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    expireTaskOfOrder(
      { board, processes, runs },
      { stops: TASK_STOPS, stepName: REVIEW_STEP },
    );
    await openBoard(page);

    const section = await openCardProcess({ page, cardTitle: EXPIRING });
    await expect(
      situationTitle(section, 'Precisa de intervenção'),
    ).toBeVisible();
    await runStep({ section, name: REVIEW_STEP })
      .getByRole('link', { name: 'Abrir as intervenções' })
      .click();

    await expect(page).toHaveURL(inWorkspace(INCIDENTS_ADDRESS));
    await expect(
      table(page).getByRole('row').filter({ hasText: REVIEW_STEP }),
    ).toHaveCount(1);
  });
});

test.describe('processos: resolver a intervenção da tarefa vencida', () => {
  test('repetir a etapa abre a tarefa de novo e tira a intervenção da lista', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = expireTaskOfOrder(
      { board, processes, runs },
      { stops: TASK_STOPS, stepName: REVIEW_STEP },
    );
    const dialog = await openResolution(page, REVIEW_STEP);
    await expect(dialog).toContainText(TASK_CAUSE);

    await dialog.getByRole('button', { name: 'Repetir etapa' }).click();

    await expect(page.getByText(ACCEPTED)).toBeVisible();
    await expect(page.getByText(EMPTY)).toBeVisible();
    expect(
      runs.world.tasks
        .filter((task) => task.cardId === EXPIRING_ID)
        .map((task) => task.state),
    ).toEqual(['expired', 'open']);
    expect(runs.openStepNames(EXPIRING_ID)).toEqual([REVIEW_STEP]);
    expect(runs.timelineTypes(runId)).toEqual(
      expect.arrayContaining([
        'run.incident-opened.v1',
        'run.incident-resolution-requested.v1',
        'run.incident-resolved.v1',
      ]),
    );
  });

  test('pular a etapa que escolhe pede o caminho, e a execução segue por ele', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    expireTaskOfOrder(
      { board, processes, runs },
      { stops: APPROVAL_STOPS, stepName: APPROVE_STEP },
    );
    const dialog = await openResolution(page, APPROVE_STEP);
    await dialog.getByLabel('O que fazer').selectOption({
      label: 'Pular a etapa',
    });

    await dialog.getByRole('button', { name: 'Pular etapa' }).click();

    await expect(dialog.getByRole('alert')).toHaveText(MISSING_EXIT);
    await dialog.getByLabel('Caminho').selectOption({ label: 'Aprovado' });
    await dialog.getByRole('button', { name: 'Pular etapa' }).click();

    await expect(page.getByText(ACCEPTED)).toBeVisible();
    await expect(page.getByText(EMPTY)).toBeVisible();
    expect(runs.openStepNames(EXPIRING_ID)).toEqual([CONCLUDE_STEP]);
  });

  test('confirmar o resultado da etapa que conclui sem dados leva a execução adiante', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    expireTaskOfOrder(
      { board, processes, runs },
      { stops: TASK_STOPS, stepName: REVIEW_STEP },
    );
    const dialog = await openResolution(page, REVIEW_STEP);
    await dialog.getByLabel('O que fazer').selectOption({
      label: 'Confirmar o resultado',
    });
    await expect(dialog).toContainText(
      'A etapa não pede valores: ela conclui sem dados.',
    );

    await dialog.getByRole('button', { name: 'Confirmar resultado' }).click();

    await expect(page.getByText(ACCEPTED)).toBeVisible();
    expect(runs.openStepNames(EXPIRING_ID)).toEqual([APPROVE_STEP]);
  });

  test('confirmar o resultado da etapa com campo pede o valor e o leva ao processo', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = expireTaskOfOrder(
      { board, processes, runs },
      { stops: [[REFUND_ID], [CONCLUDE_ID]], stepName: REFUND_STEP },
    );
    const dialog = await openResolution(page, REFUND_STEP);
    await dialog.getByLabel('O que fazer').selectOption({
      label: 'Confirmar o resultado',
    });

    await dialog.getByRole('button', { name: 'Confirmar resultado' }).click();

    await expect(dialog.getByRole('alert')).toContainText(PROTOCOL_LABEL);
    await dialog.getByLabel(PROTOCOL_LABEL).fill(PROTOCOL);
    await dialog.getByRole('button', { name: 'Confirmar resultado' }).click();

    await expect(page.getByText(ACCEPTED)).toBeVisible();
    expect(runs.openStepNames(EXPIRING_ID)).toEqual([CONCLUDE_STEP]);
    const requested = runs.world
      .timeline(runId)
      .find((entry) => entry.type === 'run.incident-resolution-requested.v1');
    expect(requested?.body).toMatchObject({
      kind: 'confirm',
      values: { protocol: PROTOCOL },
    });
    expect(
      Object.values(runs.world.run(runId).data[REFUND_ID]?.values ?? {}),
    ).toContain(PROTOCOL);
  });

  test('confirmar o resultado não cobra nem envia o campo que a resposta oculta', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = expireTaskOfOrder(
      { board, processes, runs },
      {
        stops: [[REFUND_ID], [CONCLUDE_ID]],
        stepName: REFUND_STEP,
        refundFields: CONDITIONAL_REFUND_FIELDS,
      },
    );
    const dialog = await openResolution(page, REFUND_STEP);
    await dialog.getByLabel('O que fazer').selectOption({
      label: 'Confirmar o resultado',
    });
    const kind = dialog.getByLabel(REFUND_KIND_LABEL);
    const protocol = dialog.getByLabel(PROTOCOL_LABEL);
    await expect(protocol).toHaveCount(0);
    await kind.selectOption(REFUND_ON_CARD);
    await protocol.fill(PROTOCOL);
    await kind.selectOption(REFUND_IN_CASH);
    await expect(protocol).toHaveCount(0);

    await dialog.getByRole('button', { name: 'Confirmar resultado' }).click();

    await expect(page.getByText(ACCEPTED)).toBeVisible();
    expect(runs.openStepNames(EXPIRING_ID)).toEqual([CONCLUDE_STEP]);
    const requested = runs.world
      .timeline(runId)
      .find((entry) => entry.type === 'run.incident-resolution-requested.v1');
    expect(requested?.body).toMatchObject({
      kind: 'confirm',
      values: { kind: REFUND_IN_CASH },
    });
    expect(JSON.stringify(requested?.body)).not.toContain(PROTOCOL);
  });

  test('confirmar o resultado não recebe arquivo e aponta para reabrir a tarefa', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    expireTaskOfOrder(
      { board, processes, runs },
      {
        stops: [[REFUND_ID], [REFUND_ID]],
        stepName: REFUND_STEP,
        refundFields: RECEIPT_REFUND_FIELDS,
      },
    );
    const dialog = await openResolution(page, REFUND_STEP);
    const action = dialog.getByLabel('O que fazer');
    await action.selectOption({ label: 'Confirmar o resultado' });

    await expect(dialog.getByRole('alert')).toContainText(
      `O arquivo de ${RECEIPT_LABEL} é obrigatório, e a confirmação não recebe arquivo.`,
    );
    await expect(dialog.locator('input[type="file"]')).toHaveCount(0);
    await expect(
      dialog.getByRole('button', { name: 'Confirmar resultado' }),
    ).toBeDisabled();
    await action.selectOption({ label: 'Repetir a etapa' });
    await expect(dialog.getByRole('alert')).toHaveCount(0);
  });

  test('reatribuir a tarefa reabre a etapa para o papel escolhido', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    board.defineRole(BUYERS_ROLE);
    expireTaskOfOrder(
      { board, processes, runs },
      { stops: TASK_STOPS, stepName: REVIEW_STEP },
    );
    const dialog = await openResolution(page, REVIEW_STEP);
    await dialog.getByLabel('O que fazer').selectOption({
      label: 'Reatribuir a tarefa',
    });
    await dialog.getByLabel('Para quem').selectOption({
      label: 'Um papel do espaço',
    });
    await dialog.getByLabel('Papel').selectOption({ label: BUYERS_ROLE.name });

    await dialog.getByRole('button', { name: 'Reatribuir' }).click();

    await expect(page.getByText(ACCEPTED)).toBeVisible();
    const reopened = runs.taskById(
      runs.taskIdOf({ cardId: EXPIRING_ID, stepName: REVIEW_STEP }),
    );
    expect(reopened.state).toBe('open');
    expect(reopened.assignee).toEqual({ kind: 'role', id: BUYERS_ROLE.id });
  });

  test('a intervenção que outra pessoa já resolveu recusa a resolução, e a janela explica', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = expireTaskOfOrder(
      { board, processes, runs },
      { stops: TASK_STOPS, stepName: REVIEW_STEP },
    );
    const dialog = await openResolution(page, REVIEW_STEP);
    runs.resolveElsewhere({
      runId,
      incidentId: runs.incidentIdOf({ runId, stepName: REVIEW_STEP }),
      request: { kind: 'retry' },
    });

    await dialog.getByRole('button', { name: 'Repetir etapa' }).click();

    await expect(dialog.getByRole('alert')).toHaveText(ALREADY_RESOLVED);
    expect(
      runs
        .timelineTypes(runId)
        .filter((type) => type === 'run.incident-resolution-requested.v1'),
    ).toHaveLength(1);
  });
});

const CHECKED_PROTOCOL_FIELDS: readonly object[] = [
  {
    id: 'protocol',
    label: PROTOCOL_LABEL,
    type: 'text',
    required: true,
    check: {
      connectionId: ERP_CONNECTION.connectionId,
      path: '/protocolos/{valor}',
      message: PROTOCOL_REFUSED,
      whenUnavailable: 'block',
    },
  },
];

test.describe('processos: concluir sem a conferência por API', () => {
  test('pede justificativa e confirmação, pelo teclado, a quem tem a permissão', async ({
    page,
    board,
    processes,
    runs,
    signIn,
  }) => {
    await signIn(operator('executions:override-check'));
    processes.connections.seed(ERP_CONNECTION);
    runs.world.fieldApi.refuse(PROTOCOL);
    const runId = expireTaskOfOrder(
      { board, processes, runs },
      {
        stops: [[REFUND_ID], [CONCLUDE_ID]],
        stepName: REFUND_STEP,
        refundFields: CHECKED_PROTOCOL_FIELDS,
      },
    );
    const dialog = await openResolution(page, REFUND_STEP);
    await dialog.getByLabel('O que fazer').selectOption({
      label: 'Confirmar o resultado',
    });
    await dialog.getByLabel(PROTOCOL_LABEL).fill(PROTOCOL);
    await dialog.getByRole('button', { name: 'Confirmar resultado' }).click();
    await expect(dialog.getByRole('alert').first()).toContainText(
      PROTOCOL_REFUSED,
    );

    const override = dialog.getByRole('group', {
      name: 'Concluir mesmo assim',
    });
    await override.getByRole('textbox', { name: 'Justificativa' }).fill(REASON);
    await override
      .getByRole('checkbox', {
        name: 'Confirmo concluir sem a conferência por API',
      })
      .press('Space');
    await dialog
      .getByRole('button', { name: 'Concluir mesmo assim' })
      .press('Enter');

    await expect(page.getByText(ACCEPTED)).toBeVisible();
    const requested = runs.world
      .timeline(runId)
      .find((entry) => entry.type === 'run.incident-resolution-requested.v1');
    expect(requested?.body).toMatchObject({
      override: { fields: ['protocol'], justification: REASON },
    });
  });

  test('quem não tem a permissão fica sabendo a quem pedir', async ({
    page,
    board,
    processes,
    runs,
    signIn,
  }) => {
    await signIn(operator());
    processes.connections.seed(ERP_CONNECTION);
    runs.world.fieldApi.refuse(PROTOCOL);
    expireTaskOfOrder(
      { board, processes, runs },
      {
        stops: [[REFUND_ID], [CONCLUDE_ID]],
        stepName: REFUND_STEP,
        refundFields: CHECKED_PROTOCOL_FIELDS,
      },
    );
    const dialog = await openResolution(page, REFUND_STEP);
    await dialog.getByLabel('O que fazer').selectOption({
      label: 'Confirmar o resultado',
    });
    await dialog.getByLabel(PROTOCOL_LABEL).fill(PROTOCOL);
    await dialog.getByRole('button', { name: 'Confirmar resultado' }).click();

    await expect(dialog).toContainText(
      'Só quem tem a permissão "Concluir sem a conferência por API"',
    );
    await expect(
      dialog.getByRole('group', { name: 'Concluir mesmo assim' }),
    ).toHaveCount(0);
  });
});

test.describe('processos: resolver a intervenção da espera por vaga vencida', () => {
  test('a janela oferece só repetir e pular, e pular leva o processo ao passo seguinte', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    expireCapacityWaitOfOrder({ board, processes, runs });
    const dialog = await openResolution(page, FIRST_STEP);
    await expect(dialog).toContainText(CAPACITY_CAUSE);
    await expect(
      dialog.getByLabel('O que fazer').getByRole('option'),
    ).toHaveText(['Repetir a etapa', 'Pular a etapa']);
    await dialog.getByLabel('O que fazer').selectOption({
      label: 'Pular a etapa',
    });

    await dialog.getByRole('button', { name: 'Pular etapa' }).click();

    await expect(page.getByText(ACCEPTED)).toBeVisible();
    await expect(page.getByText(EMPTY)).toBeVisible();
    expect(runs.openStepNames(WAITING_ID)).toEqual([FIRST_STEP]);
  });

  test('repetir pede o marco de novo: a espera volta à fila e a etapa espera o quadro', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = expireCapacityWaitOfOrder({ board, processes, runs });
    const dialog = await openResolution(page, FIRST_STEP);

    await dialog.getByRole('button', { name: 'Repetir etapa' }).click();

    await expect(page.getByText(ACCEPTED)).toBeVisible();
    const waiting = runs.world.board.cards.find(
      (card) => card.id === WAITING_ID,
    );
    expect(waiting?.capacityWait?.state).toBe('waiting');
    expect(
      runs.world.run(runId).activations.map((activation) => activation.waiting),
    ).toEqual(['milestone']);
  });
});

interface PostedResolution {
  readonly status: number;
  readonly code: string;
}

interface ResolutionPost {
  readonly runId: string;
  readonly incidentId: string;
  readonly body: Readonly<Record<string, unknown>>;
}

/**
 * O pedido que a janela não faz, pela própria origem do painel, onde o falso do `run` responde e o contrato confere:
 * serve para as recusas que a tela não provoca.
 */
async function postResolution(
  page: Page,
  { runId, incidentId, body }: ResolutionPost,
): Promise<PostedResolution> {
  const url = `/panel-api/v1/workspaces/${E2E_WORKSPACE.id}/runs/${runId}/incidents/${incidentId}/resolutions`;
  return page.evaluate(
    async (call) => {
      const response = await fetch(call.url, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'Idempotency-Key': call.key,
        },
        body: JSON.stringify(call.body),
      });
      const answered = (await response.json()) as {
        readonly error?: { readonly code?: string };
      };
      return { status: response.status, code: answered.error?.code ?? '' };
    },
    { url, key: `e2e-${incidentId}-${Date.now()}`, body },
  );
}

test.describe('processos: recusas da resolução pelo serviço', () => {
  test('a resolução que a causa não permite e o pedido que não cabe voltam como recusa do contrato', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const runId = expireCapacityWaitOfOrder({ board, processes, runs });
    const incidentId = runs.incidentIdOf({ runId, stepName: FIRST_STEP });
    await page.goto(INCIDENTS_ADDRESS);

    const notAllowed = await postResolution(page, {
      runId,
      incidentId,
      body: { kind: 'reassign', assignee: { kind: 'anyone' } },
    });
    const notFitting = await postResolution(page, {
      runId,
      incidentId,
      body: { kind: 'retry', exit: 'approved' },
    });

    expect(notAllowed).toEqual({ status: 422, code: 'resolution_not_allowed' });
    expect(notFitting).toEqual({ status: 400, code: 'invalid_input' });
    expect(runs.incidentById({ runId, incidentId }).state).toBe('open');
  });
});
