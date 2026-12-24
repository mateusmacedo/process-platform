import { expect, type Locator, type Page } from '@playwright/test';
import { openBoard } from './support/board-screen';
import {
  BUYERS_ROLE,
  E2E_PERSON,
  OTHER_PERSON,
} from './support/board-service/baseline';
import type { WorkspaceGroup } from './support/board-service/world';
import { seedBinding } from './support/board-setup';
import { decisionDialog, openCardProcess } from './support/card-process-screen';
import type { ProcessRuns } from './support/execution/process-runs';
import type { ScriptStep } from './support/execution/run-scripts';
import {
  type CandidateRecord,
  candidatesOf,
} from './support/execution/task-candidates';
import { assignCandidates } from './support/execution/task-claims';
import { MAIN_PROCESS_ID } from './support/process-documents';
import { SIGNED_IN_OTHER_PERSON, test } from './support/session-test';
import { candidatesAskedOf } from './support/task-service/task-request';

const CARD = 'Item 4';
const CARD_ID = 'item-4';
const STEP = 'Primeira etapa';
const BUYERS = `Papel ${BUYERS_ROLE.name}`;
const EMPTY_INBOX = 'Nenhuma tarefa para você neste espaço.';
const NOT_FOUND_PERSON = 'Uma pessoa não encontrada no espaço';
const OF_THE_ROLE: ScriptStep = {
  step: 'task-1',
  assignee: { kind: 'role', id: BUYERS_ROLE.id },
};

/** O grupo em que só a outra pessoa está. */
const TAX_GROUP: WorkspaceGroup = {
  id: 'group-tax',
  kind: 'group',
  name: 'Fiscal',
  members: [OTHER_PERSON.personId],
};
const MANAGER_POSITION: WorkspaceGroup = {
  id: 'position-manager',
  kind: 'position',
  name: 'Gerente',
  members: [],
};
const SOUTH_UNIT: WorkspaceGroup = {
  id: 'unit-south',
  kind: 'unit',
  name: 'Filial Sul',
  members: [],
};

function inbox(page: Page): Locator {
  return page.getByRole('table', { name: 'Minhas tarefas' });
}

function stepRow(page: Page): Locator {
  return inbox(page).getByRole('row').filter({ hasText: STEP });
}

function stepButton(row: Locator, label: string): Locator {
  return row.getByRole('button', { name: `${label}: ${STEP}` });
}

interface StepStart {
  readonly runs: ProcessRuns;
  readonly step: ScriptStep;
}

/** Começa no card a execução do processo da base parada na etapa dada e devolve o id da tarefa dela. */
function startStep({ runs, step }: StepStart): string {
  runs.script({ processId: MAIN_PROCESS_ID, stops: [[step]] });
  runs.startOnCard({ cardId: CARD_ID, bindingKey: MAIN_PROCESS_ID });
  return runs.taskIdOf({ cardId: CARD_ID, stepName: STEP });
}

interface TaskOfRuns {
  readonly runs: ProcessRuns;
  readonly taskId: string;
}

/** Os candidatos que o `task` simulado guarda agora. */
function candidatesNow({
  runs,
  taskId,
}: TaskOfRuns): readonly CandidateRecord[] {
  return candidatesOf({ world: runs.world, task: runs.taskById(taskId) });
}

function reassignDialog(page: Page): Locator {
  return page.getByRole('dialog', { name: `Reatribuir: ${STEP}` });
}

function confirmReassign(page: Page): Locator {
  return reassignDialog(page).getByRole('button', {
    name: 'Reatribuir',
    exact: true,
  });
}

function candidateBox(page: Page, name: string): Locator {
  return reassignDialog(page).getByRole('checkbox', { name, exact: true });
}

interface Reassignment {
  readonly page: Page;
  /** Os candidatos a marcar, ou a desmarcar quando a tarefa já os tem, pelo nome. */
  readonly toggled: readonly string[];
}

/** Reatribui a tarefa da etapa pela janela "Reatribuir" da caixa. */
async function reassign({ page, toggled }: Reassignment): Promise<void> {
  await stepButton(stepRow(page), 'Reatribuir').click();
  await reassignDialog(page)
    .getByLabel('Para quem')
    .selectOption({ label: 'Candidatos escolhidos' });
  for (const name of toggled) {
    await candidateBox(page, name).click();
  }
  await confirmReassign(page).click();
  await expect(reassignDialog(page)).toBeHidden();
  await expect(page.getByText(`${STEP}: tarefa reatribuída.`)).toBeVisible();
}

/** O que o `task` simulado responde a um corpo de reatribuição que ele recusa. */
function refusalOf(body: unknown): unknown {
  try {
    return candidatesAskedOf(body);
  } catch (refusal) {
    return refusal;
  }
}

test.beforeEach(({ board }) => {
  seedBinding({
    board,
    binding: { triggerColumnId: 'done', processId: MAIN_PROCESS_ID },
  });
  board.defineRole(BUYERS_ROLE);
  board.giveRoles({
    personId: E2E_PERSON.personId,
    roleIds: [BUYERS_ROLE.id],
  });
});

test.describe('processos: tarefas atribuídas a pessoas e papéis', () => {
  test('quem tem o papel vê a tarefa na caixa, assume e decide', async ({
    page,
    runs,
  }) => {
    const taskId = startStep({ runs, step: OF_THE_ROLE });

    await page.goto('/processos/tarefas');
    const row = stepRow(page);
    await expect(row).toContainText(BUYERS);
    await expect(row).toContainText('Ninguém');
    await stepButton(row, 'Assumir').click();
    await expect(
      page.getByText(
        `${STEP}: tarefa assumida. Ela fica com você até decidir ou devolver.`,
      ),
    ).toBeVisible();
    await expect(stepButton(row, 'Devolver')).toBeVisible();
    await expect(row).toContainText('Você');
    expect(runs.taskById(taskId).claim?.personId).toBe(E2E_PERSON.personId);

    await stepButton(row, 'Decidir').click();
    const dialog = decisionDialog({ page, stepName: STEP });
    await dialog.getByRole('button', { name: 'Concluir etapa' }).click();

    await expect(dialog).toBeHidden();
    await expect(
      page.getByText(
        `${STEP}: Decisão gravada. O processo segue em instantes.`,
      ),
    ).toBeVisible();
    await expect(page.getByText(EMPTY_INBOX)).toBeVisible();
    expect(runs.taskById(taskId).decision?.decidedBy).toBe(E2E_PERSON.personId);
    expect(runs.lifecycleOf(CARD_ID)).toBe('closed');
  });

  test('quem não tem o papel não vê a tarefa na caixa, na visão "Etapas" nem no card', async ({
    page,
    runs,
    signIn,
  }) => {
    startStep({ runs, step: OF_THE_ROLE });
    await signIn(SIGNED_IN_OTHER_PERSON);

    await page.goto('/processos/tarefas');
    await expect(page.getByText(EMPTY_INBOX)).toBeVisible();

    await openBoard(page);
    await page.getByRole('button', { name: 'Etapas' }).click();
    await expect(
      page.getByText('Nenhuma etapa pendente no quadro.'),
    ).toBeVisible();

    await page.getByRole('button', { name: 'Quadro', exact: true }).click();
    const section = await openCardProcess({ page, cardTitle: CARD });
    await expect(section).toContainText(
      'Esta etapa é de outra pessoa, ou de um papel, grupo, cargo ou unidade de que você não faz parte neste espaço.',
    );
    await expect(
      section.getByRole('button', { name: 'Decidir a etapa' }),
    ).toHaveCount(0);
  });

  test('o papel ganho vale na leitura seguinte da caixa', async ({
    page,
    board,
    runs,
    signIn,
  }) => {
    startStep({ runs, step: OF_THE_ROLE });
    await signIn(SIGNED_IN_OTHER_PERSON);
    await page.goto('/processos/tarefas');
    await expect(page.getByText(EMPTY_INBOX)).toBeVisible();

    board.giveRoles({
      personId: OTHER_PERSON.personId,
      roleIds: [BUYERS_ROLE.id],
    });
    await page.reload();

    const row = stepRow(page);
    await expect(row).toContainText(BUYERS);
    await expect(stepButton(row, 'Assumir')).toBeVisible();
    await expect(stepButton(row, 'Reatribuir')).toHaveCount(0);
  });

  test('a tarefa assumida por outra pessoa fica sem assumir nem decidir', async ({
    page,
    board,
    runs,
  }) => {
    board.giveRoles({
      personId: OTHER_PERSON.personId,
      roleIds: [BUYERS_ROLE.id],
    });
    const taskId = startStep({ runs, step: OF_THE_ROLE });
    runs.claimAs({ taskId, personId: OTHER_PERSON.personId });

    await page.goto('/processos/tarefas');

    const row = stepRow(page);
    await expect(row).toContainText(OTHER_PERSON.name);
    await expect(stepButton(row, 'Assumir')).toHaveCount(0);
    await expect(stepButton(row, 'Decidir')).toHaveCount(0);
    await expect(stepButton(row, 'Reatribuir')).toBeVisible();
  });

  test('a tarefa com o prazo vencido aparece como vencida, sem assumir nem decidir', async ({
    page,
    runs,
  }) => {
    startStep({
      runs,
      step: { step: 'task-1', dueAt: '2026-01-05T12:00:00Z' },
    });

    await page.goto('/processos/tarefas');

    const row = stepRow(page);
    await expect(row).toContainText('Vencido em');
    await expect(row).toContainText('Vencida');
    await expect(stepButton(row, 'Assumir')).toHaveCount(0);
    await expect(stepButton(row, 'Decidir')).toHaveCount(0);
  });

  test('a decisão que chega depois do vencimento é recusada', async ({
    page,
    runs,
  }) => {
    const taskId = startStep({ runs, step: { step: 'task-1' } });
    await page.goto('/processos/tarefas');
    await stepButton(stepRow(page), 'Decidir').click();
    const dialog = decisionDialog({ page, stepName: STEP });
    await expect(dialog).toBeVisible();

    runs.expire(taskId);
    await dialog.getByRole('button', { name: 'Concluir etapa' }).click();

    await expect(
      dialog
        .getByRole('alert')
        .filter({ hasText: 'O prazo desta tarefa venceu' }),
    ).toContainText(
      'O prazo desta tarefa venceu: o processo segue pelo caminho de vencimento.',
    );
    expect(runs.taskById(taskId).state).toBe('expired');
    expect(runs.taskById(taskId).decision).toBeNull();
  });

  test('quem distribui as tarefas reatribui a um papel e a uma pessoa, e a pessoa a recebe na caixa', async ({
    page,
    runs,
    signIn,
  }) => {
    const taskId = startStep({ runs, step: { step: 'task-1' } });
    await page.goto('/processos/tarefas');
    await expect(stepRow(page)).toContainText('Qualquer membro');

    await reassign({ page, toggled: [BUYERS_ROLE.name] });
    await expect(stepRow(page)).toContainText(BUYERS);
    expect(candidatesNow({ runs, taskId })).toEqual([
      { kind: 'role', id: BUYERS_ROLE.id },
    ]);

    await reassign({ page, toggled: [BUYERS_ROLE.name, OTHER_PERSON.name] });
    await expect(page.getByText(EMPTY_INBOX)).toBeVisible();
    expect(candidatesNow({ runs, taskId })).toEqual([
      { kind: 'person', id: OTHER_PERSON.personId },
    ]);

    await signIn(SIGNED_IN_OTHER_PERSON);
    await page.goto('/processos/tarefas');
    const row = stepRow(page);
    await expect(row).toContainText('Você');
    await expect(stepButton(row, 'Assumir')).toBeVisible();
    await expect(stepButton(row, 'Reatribuir')).toHaveCount(0);
  });

  test('quem distribui as tarefas reatribui pelo card a tarefa de outra pessoa', async ({
    page,
    runs,
  }) => {
    const taskId = startStep({
      runs,
      step: {
        step: 'task-1',
        assignee: { kind: 'person', id: OTHER_PERSON.personId },
      },
    });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await expect(section).toContainText('Aguardando decisão');
    await expect(
      section.getByRole('button', { name: 'Decidir a etapa' }),
    ).toHaveCount(0);

    await section.getByRole('button', { name: 'Reatribuir a etapa' }).click();
    await reassignDialog(page)
      .getByLabel('Para quem')
      .selectOption({ label: 'Qualquer membro com a permissão' });
    await confirmReassign(page).click();

    await expect(reassignDialog(page)).toBeHidden();
    expect(candidatesNow({ runs, taskId })).toEqual([
      { kind: 'anyone', id: null },
    ]);
    await expect(
      section.getByRole('button', { name: 'Decidir a etapa' }),
    ).toBeVisible();
  });
});

test.describe('processos: tarefas com vários candidatos', () => {
  test('quem distribui indica um grupo, quem está nele assume, e quem não está fica sem a ação', async ({
    page,
    board,
    runs,
    signIn,
  }) => {
    board.defineGroup(TAX_GROUP);
    const taskId = startStep({ runs, step: { step: 'task-1' } });
    await page.goto('/processos/tarefas');

    await reassign({ page, toggled: [TAX_GROUP.name] });

    await expect(page.getByText(EMPTY_INBOX)).toBeVisible();
    expect(candidatesNow({ runs, taskId })).toEqual([
      { kind: 'group', id: TAX_GROUP.id },
    ]);
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await expect(section).toContainText('Responde: Grupo Fiscal');
    await expect(
      section.getByRole('button', { name: 'Reatribuir a etapa' }),
    ).toBeVisible();
    await expect(
      section.getByRole('button', { name: 'Decidir a etapa' }),
    ).toHaveCount(0);

    await signIn(SIGNED_IN_OTHER_PERSON);
    await page.goto('/processos/tarefas');
    const row = stepRow(page);
    await expect(row).toContainText('Grupo Fiscal');
    await stepButton(row, 'Assumir').click();
    await expect(stepButton(row, 'Devolver')).toBeVisible();
    expect(runs.taskById(taskId).claim?.personId).toBe(OTHER_PERSON.personId);
  });

  test('quem entra no grupo passa a ver a tarefa dele na leitura seguinte da caixa', async ({
    page,
    board,
    runs,
    signIn,
  }) => {
    board.defineGroup({ ...TAX_GROUP, members: [] });
    const taskId = startStep({ runs, step: { step: 'task-1' } });
    assignCandidates({
      world: runs.world,
      taskId,
      candidates: [{ kind: 'group', id: TAX_GROUP.id }],
    });
    await signIn(SIGNED_IN_OTHER_PERSON);
    await page.goto('/processos/tarefas');
    await expect(page.getByText(EMPTY_INBOX)).toBeVisible();

    board.defineGroup(TAX_GROUP);
    await page.reload();

    await expect(stepButton(stepRow(page), 'Assumir')).toBeVisible();
    await expect(stepButton(stepRow(page), 'Reatribuir')).toHaveCount(0);
  });

  test('reatribui pela janela a uma pessoa, um papel, um grupo, um cargo e uma unidade de uma vez', async ({
    page,
    board,
    runs,
  }) => {
    for (const group of [TAX_GROUP, MANAGER_POSITION, SOUTH_UNIT]) {
      board.defineGroup(group);
    }
    const taskId = startStep({ runs, step: { step: 'task-1' } });
    await page.goto('/processos/tarefas');

    await reassign({
      page,
      toggled: [
        OTHER_PERSON.name,
        BUYERS_ROLE.name,
        TAX_GROUP.name,
        MANAGER_POSITION.name,
        SOUTH_UNIT.name,
      ],
    });

    await expect(stepRow(page)).toContainText(
      `Grupo Fiscal, ${OTHER_PERSON.name}, Cargo Gerente, ${BUYERS}, Unidade Filial Sul`,
    );
    await expect(stepButton(stepRow(page), 'Assumir')).toBeVisible();
    expect(candidatesNow({ runs, taskId })).toEqual([
      { kind: 'group', id: TAX_GROUP.id },
      { kind: 'person', id: OTHER_PERSON.personId },
      { kind: 'position', id: MANAGER_POSITION.id },
      { kind: 'role', id: BUYERS_ROLE.id },
      { kind: 'unit', id: SOUTH_UNIT.id },
    ]);
  });

  test('a pessoa que saiu do espaço é recusada na janela, que a deixa tirar', async ({
    page,
    runs,
  }) => {
    const taskId = startStep({
      runs,
      step: { step: 'task-1', assignee: { kind: 'person', id: 'person-gone' } },
    });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await expect(section).toContainText(`Responde: ${NOT_FOUND_PERSON}`);
    await section.getByRole('button', { name: 'Reatribuir a etapa' }).click();
    await expect(candidateBox(page, NOT_FOUND_PERSON)).toBeChecked();

    await candidateBox(page, BUYERS_ROLE.name).click();
    await confirmReassign(page).click();
    await expect(reassignDialog(page).getByRole('alert')).toHaveText(
      `${STEP}: Uma das pessoas escolhidas não participa mais deste espaço. Tire-a da escolha e tente de novo. Fora do espaço: ${NOT_FOUND_PERSON}.`,
    );

    await candidateBox(page, NOT_FOUND_PERSON).click();
    await confirmReassign(page).click();
    await expect(reassignDialog(page)).toBeHidden();
    expect(candidatesNow({ runs, taskId })).toEqual([
      { kind: 'role', id: BUYERS_ROLE.id },
    ]);
  });

  test('o task simulado recusa o corpo que o serviço recusaria, inclusive o de um responsável só', () => {
    const group = { kind: 'group', id: TAX_GROUP.id };
    const bodies: readonly unknown[] = [
      { kind: 'role', id: BUYERS_ROLE.id },
      { candidates: [] },
      { candidates: Array.from({ length: 21 }, () => group) },
      { candidates: [{ kind: 'group' }] },
      { candidates: [{ kind: 'team', id: 'team-1' }] },
      { candidates: [{ kind: 'anyone', id: 'person-1' }] },
      { candidates: [{ kind: 'anyone' }, group] },
    ];

    for (const body of bodies) {
      expect(refusalOf(body)).toMatchObject({
        status: 400,
        code: 'invalid_input',
      });
    }
    expect(refusalOf({ candidates: [group] })).toEqual([group]);
  });
});
