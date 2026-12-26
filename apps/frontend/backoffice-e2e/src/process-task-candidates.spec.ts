import { expect, type Locator, type Page } from '@playwright/test';

import { openBoard } from './support/board-screen';
import {
  BUYERS_ROLE,
  E2E_PERSON,
  OTHER_PERSON,
} from './support/board-service/baseline';
import type { WorkspaceGroup } from './support/board-service/world';
import { seedBinding } from './support/board-setup';
import { openCardProcess } from './support/card-process-screen';
import { MAIN_PROCESS_ID } from './support/process-documents';
import {
  connect,
  endNode,
  processWithDraft,
  startNode,
} from './support/process-drafts';
import {
  openEditor,
  properties,
  selectNode,
} from './support/process-editor-screen';
import type { JsonObject } from './support/process-service/records';
import type { ProcessWorld } from './support/process-service/world';
import { saveDraft } from './support/process-workspace-screen';
import { SIGNED_IN_OTHER_PERSON, test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const PROCESS_ID = 'process-candidates';
const STEP_ID = 'review';
const STEP = 'Revisar o pedido';
const CHOSEN = 'Candidatos escolhidos';
const CARD_ASSIGNEE = 'O responsável do cartão';
const CARD = 'Item 4';
const CARD_ID = 'item-4';
const MAIN_STEP = 'Primeira etapa';
const NO_CANDIDATE = 'Indique quem a faz';

/** O grupo em que só a outra pessoa está. */
const TAX_GROUP: WorkspaceGroup = {
  id: 'group-tax',
  kind: 'group',
  name: 'Fiscal',
  members: [OTHER_PERSON.personId],
};

/** O cargo que a regra procura na unidade de quem iniciou. */
const MANAGER_POSITION: WorkspaceGroup = {
  id: 'position-manager',
  kind: 'position',
  name: 'Gestor',
  members: [OTHER_PERSON.personId],
};

interface SavedNode {
  readonly id: string;
  readonly data: JsonObject;
}

/** O rascunho gravado, no formato do editor, só com o que o teste lê. */
interface SavedDraft {
  readonly graph: { readonly nodes: readonly SavedNode[] };
}

/** O responsável e os candidatos gravados no bloco. */
function savedResponsibles(processes: ProcessWorld): readonly unknown[] {
  const draft = JSON.parse(processes.draftText(PROCESS_ID)) as SavedDraft;
  const step = draft.graph.nodes.find((node) => node.id === STEP_ID);
  return [step?.data.assignee, step?.data.candidates];
}

function seedStep(processes: ProcessWorld): void {
  processes.seed(
    processWithDraft({
      id: PROCESS_ID,
      name: 'Pedido com candidatos',
      draft: {
        nodes: [
          startNode({ x: 40, y: 0 }),
          {
            id: STEP_ID,
            type: 'human-task',
            position: { x: 0, y: 120 },
            data: {
              label: STEP,
              assignee: { kind: 'role', id: BUYERS_ROLE.id },
            },
          },
          endNode({ x: 40, y: 300 }),
        ],
        edges: [connect({ source: 'start', target: STEP_ID })],
      },
    }),
  );
}

async function openStep(page: Page): Promise<Locator> {
  await openEditor(page, {
    address: `/processos?processo=${PROCESS_ID}`,
    block: STEP,
  });
  await selectNode(page, STEP);
  return properties(page);
}

function candidate(panel: Locator, name: string): Locator {
  return panel.getByRole('checkbox', { name, exact: true });
}

test.beforeEach(({ board }) => {
  board.defineRole(BUYERS_ROLE);
  board.defineGroup(TAX_GROUP);
  board.defineGroup(MANAGER_POSITION);
});

test.describe('Candidatos da tarefa no editor', () => {
  test('troca o responsável pelos candidatos, grava a lista e a reabre assim', async ({
    page,
    processes,
  }) => {
    seedStep(processes);
    const panel = await openStep(page);

    await panel
      .getByLabel('Responsável', { exact: true })
      .selectOption({ label: CHOSEN });
    await expect(candidate(panel, BUYERS_ROLE.name)).toBeChecked();
    await candidate(panel, TAX_GROUP.name).check();
    await candidate(panel, OTHER_PERSON.name).check();
    await candidate(panel, CARD_ASSIGNEE).check();

    await expect(panel.getByText('4 candidatos escolhidos.')).toBeVisible();
    await saveDraft(page);
    await expect
      .poll(() => savedResponsibles(processes))
      .toEqual([
        undefined,
        [
          { kind: 'role', id: BUYERS_ROLE.id },
          { kind: 'group', id: TAX_GROUP.id },
          { kind: 'person', id: OTHER_PERSON.personId },
          { kind: 'card-assignee' },
        ],
      ]);

    const reopened = await openStep(page);
    await expect(
      reopened.getByLabel('Responsável', { exact: true }),
    ).toHaveValue('candidates');
    for (const name of [
      BUYERS_ROLE.name,
      TAX_GROUP.name,
      OTHER_PERSON.name,
      CARD_ASSIGNEE,
    ]) {
      await expect(candidate(reopened, name)).toBeChecked();
    }
  });

  test('o gestor da unidade de quem iniciou vira uma regra, que volta ao reabrir', async ({
    page,
    processes,
  }) => {
    seedStep(processes);
    const panel = await openStep(page);

    await panel
      .getByLabel('Responsável', { exact: true })
      .selectOption({ label: CHOSEN });
    await panel
      .getByRole('button', { name: 'Adicionar candidato por regra' })
      .click();
    const rule = panel.getByRole('group', { name: '2º candidato' });
    await rule
      .getByLabel('Cargo', { exact: true })
      .selectOption({ label: MANAGER_POSITION.name });
    await panel
      .getByRole('button', { name: 'Adicionar candidato por regra' })
      .click();
    const other = panel.getByRole('group', { name: '3º candidato' });
    await other.getByLabel('Tipo').selectOption({ label: 'Pessoa' });
    await other
      .getByLabel('Quem é')
      .selectOption({ label: 'Calcular por expressão' });
    await other
      .getByLabel('Quem vale')
      .selectOption({ label: 'De qualquer unidade' });
    await other
      .getByLabel('Expressão do 3º candidato')
      .fill('execucao.iniciadaPor');

    await expect(panel.getByText('3 candidatos escolhidos.')).toBeVisible();
    await saveDraft(page);
    await expect
      .poll(() => savedResponsibles(processes))
      .toEqual([
        undefined,
        [
          { kind: 'role', id: BUYERS_ROLE.id },
          {
            kind: 'position',
            id: MANAGER_POSITION.id,
            sameUnitAs: 'execucao.iniciadaPor',
          },
          { kind: 'person', expression: 'execucao.iniciadaPor' },
        ],
      ]);

    const reopened = await openStep(page);
    await expect(
      reopened
        .getByRole('group', { name: '2º candidato' })
        .getByLabel('Cargo', { exact: true }),
    ).toHaveValue(MANAGER_POSITION.id);
    await expect(reopened.getByLabel('Expressão do 3º candidato')).toHaveValue(
      'execucao.iniciadaPor',
    );
  });

  test('voltar a qualquer membro tira a lista', async ({ page, processes }) => {
    seedStep(processes);
    const panel = await openStep(page);
    const responsible = panel.getByLabel('Responsável', { exact: true });

    await responsible.selectOption({ label: CHOSEN });
    await saveDraft(page);
    await expect
      .poll(() => savedResponsibles(processes))
      .toEqual([undefined, [{ kind: 'role', id: BUYERS_ROLE.id }]]);
    await responsible.selectOption({
      label: 'Qualquer membro com a permissão',
    });

    await saveDraft(page);
    await expect
      .poll(() => savedResponsibles(processes))
      .toEqual([undefined, undefined]);
  });
});

test.describe('Candidatos da tarefa na execução', () => {
  test.beforeEach(({ board }) => {
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: MAIN_PROCESS_ID },
    });
  });

  test('cada candidato do desenho vê a tarefa na caixa e pode assumi-la', async ({
    page,
    runs,
    signIn,
  }) => {
    runs.script({
      processId: MAIN_PROCESS_ID,
      stops: [
        [
          {
            step: 'task-1',
            candidates: [
              { kind: 'group', id: TAX_GROUP.id },
              { kind: 'person', id: E2E_PERSON.personId },
            ],
          },
        ],
      ],
    });
    runs.startOnCard({ cardId: CARD_ID, bindingKey: MAIN_PROCESS_ID });
    const claim = page.getByRole('button', { name: `Assumir: ${MAIN_STEP}` });

    await page.goto('/processos/tarefas');
    await expect(claim).toBeVisible();
    await signIn(SIGNED_IN_OTHER_PERSON);
    await page.goto('/processos/tarefas');

    await expect(claim).toBeVisible();
  });

  test('a etapa sem candidato pede a indicação, e quem distribui a resolve pelo cartão', async ({
    page,
    runs,
  }) => {
    runs.script({
      processId: MAIN_PROCESS_ID,
      stops: [[{ step: 'task-1', candidates: [] }]],
    });
    runs.startOnCard({ cardId: CARD_ID, bindingKey: MAIN_PROCESS_ID });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await expect(section).toContainText('Responde: Sem candidato');
    await expect(
      section.getByText(NO_CANDIDATE, { exact: true }),
    ).toBeVisible();
    await section.getByText('Linha do tempo', { exact: true }).click();
    await expect(section).toContainText(
      `Etapa "${MAIN_STEP}" sem candidato: indique quem a faz`,
    );

    await section.getByRole('button', { name: 'Reatribuir a etapa' }).click();
    const dialog = page.getByRole('dialog', {
      name: `Reatribuir: ${MAIN_STEP}`,
    });
    await candidate(dialog, OTHER_PERSON.name).check();
    await dialog
      .getByRole('button', { name: 'Reatribuir', exact: true })
      .click();

    await expect(dialog).toBeHidden();
    await expect(section).toContainText(`Responde: ${OTHER_PERSON.name}`);
    await expect(section.getByText(NO_CANDIDATE, { exact: true })).toHaveCount(
      0,
    );
  });
});
