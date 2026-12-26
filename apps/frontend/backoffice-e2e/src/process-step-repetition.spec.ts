import { expect, type Locator, type Page } from '@playwright/test';

import { openBoard } from './support/board-screen';
import { E2E_PERSON, OTHER_PERSON } from './support/board-service/baseline';
import type { WorkspaceMember } from './support/board-service/world';
import { seedBinding } from './support/board-setup';
import {
  completeStep,
  decisionDialog,
  openCardProcess,
  openStepDecision,
  runStep,
  startLinkedProcess,
} from './support/card-process-screen';
import type { ProcessRuns } from './support/execution/process-runs';
import type { ScriptStop } from './support/execution/run-scripts';
import { decideTask } from './support/execution/task-decisions';
import {
  canvas,
  openEditor,
  properties,
  selectNode,
} from './support/process-editor-screen';
import {
  APPROVAL_ID,
  APPROVAL_STEP,
  approvalDocument,
  CARD,
  CARD_ID,
  COMPARE_ID,
  COMPARE_STEP,
  LIST_ID,
  LIST_STEP,
  PRICE_LABEL,
  PROCESS_BINDING,
  PROCESS_ID,
  PROCESS_NAME,
  QUOTE_ID,
  QUOTE_STEP,
  quotationDocument,
  SUPPLIERS,
  SUPPLIERS_FIELD_ID,
  SUPPLIERS_LABEL,
  seedPublished,
} from './support/process-repetition';
import { publish } from './support/process-workspace-screen';
import { openCurrentStep, runDiagram } from './support/run-diagram-screen';
import { type SessionFixtures, test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const DECIDE = 'Decidir a etapa';
const FIRST = 'Instância 1 de 3';
const SECOND = 'Instância 2 de 3';
const THIRD = 'Instância 3 de 3';
const THIRD_PERSON: WorkspaceMember = {
  personId: 'person-bia',
  name: 'Bia Lima',
  email: 'bia@e2e.local',
  roles: [],
};
const DISMISSED = 'Tarefa dispensada: a condição de conclusão encerrou a etapa';
const TOO_LATE =
  'O processo seguiu sem esta tarefa: ela foi superada e não aceita mais ação.';
const SOURCE_CAUSE =
  'O processo não conseguiu calcular quantas instâncias a etapa abre.';
const SOURCE_FAILURE =
  'A expressão precisa resultar em um número inteiro de 0 a 100.';

/** A instância em curso, na seção "Processo" do cartão, pelo que a distingue ("Instância 1 de 3: Papelaria Sul"). */
function instanceStep(section: Locator, instance: string): Locator {
  return runStep({ section, name: QUOTE_STEP }).filter({ hasText: instance });
}

interface InstanceAnswer {
  readonly page: Page;
  readonly section: Locator;
  readonly instance: string;
  readonly price: string;
}

/** Responde a cotação de um fornecedor pela janela da etapa, que diz qual instância é. */
async function answerQuote({ page, section, instance, price }: InstanceAnswer) {
  await instanceStep(section, instance)
    .getByRole('button', { name: DECIDE })
    .click();
  const dialog = decisionDialog({ page, stepName: QUOTE_STEP });
  await expect(dialog.getByText(instance, { exact: true })).toBeVisible();
  await dialog.getByLabel(PRICE_LABEL).fill(price);
  await dialog.getByRole('button', { name: 'Concluir etapa' }).click();
  await expect(dialog).toBeHidden();
}

/** Escolhe "Aprovado" na janela da aprovação e manda a decisão. */
async function approve(dialog: Locator): Promise<void> {
  await dialog.getByLabel('Caminho').selectOption({ label: 'Aprovado' });
  await dialog.getByRole('button', { name: 'Seguir pelo caminho' }).click();
}

interface InstanceTask {
  readonly runs: ProcessRuns;
  readonly loopCounter: number;
}

function approvalTask({ runs, loopCounter }: InstanceTask) {
  const task = runs.world.tasks.find(
    (candidate) =>
      candidate.stepName === APPROVAL_STEP &&
      candidate.repetition?.loopCounter === loopCounter,
  );
  if (task === undefined) {
    throw new Error(`A aprovação não abriu a instância ${loopCounter}.`);
  }
  return task;
}

interface ApprovalElsewhere extends InstanceTask {
  readonly personId: string;
}

/** O candidato aprova a instância dele sem a tela. */
function approveElsewhere({
  runs,
  loopCounter,
  personId,
}: ApprovalElsewhere): void {
  decideTask({
    world: runs.world,
    taskId: approvalTask({ runs, loopCounter }).taskId,
    asked: {
      action: 'choose',
      exits: ['approved'],
      values: {},
      note: null,
      exception: null,
    },
    by: {
      personId,
      permissions: new Set(['tasks:read', 'tasks:complete']),
      roles: new Set(),
    },
  });
}

/** A aprovação por candidato, na ordem dada, que a condição encerra com dois "Aprovado". */
function approvalStops(personIds: readonly string[]): readonly ScriptStop[] {
  const instances = personIds.map((id) => ({
    candidate: { kind: 'person' as const, id },
  }));
  const endsWith = { exit: 'Aprovado', answers: 2 };
  return [
    [{ step: APPROVAL_ID, repetition: { instances, endsWith } }],
    [COMPARE_ID],
  ];
}

interface ApprovalRun
  extends Pick<SessionFixtures, 'board' | 'processes' | 'runs'> {
  /** Os candidatos, um por instância, na ordem delas. */
  readonly people: readonly WorkspaceMember[];
}

/** O cartão com a aprovação em curso, uma instância por candidato. */
function startApproval({ board, processes, runs, people }: ApprovalRun): void {
  const personIds = people.map(({ personId }) => personId);
  board.addMember(THIRD_PERSON);
  seedPublished({
    board,
    processes,
    runs,
    document: approvalDocument(personIds),
    stops: approvalStops(personIds),
  });
  runs.startOnCard({ cardId: CARD_ID, bindingKey: PROCESS_ID });
}

interface InstancesOfRun {
  readonly page: Page;
  readonly runId: string;
}

/** As instâncias em curso da cotação, no painel da etapa atual do diagrama da execução. */
async function openInstances({
  page,
  runId,
}: InstancesOfRun): Promise<Locator> {
  await page.goto(`/processos/execucao?run=${runId}`);
  const panel = await openCurrentStep({ page, step: QUOTE_STEP });
  return panel.getByRole('region', { name: 'Instâncias em curso' });
}

test.describe('processos: etapa que se repete', () => {
  test('desenha a cotação por item da lista, publica, e cada fornecedor tem a sua tarefa, com as respostas na etapa seguinte', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    processes.seed({
      id: PROCESS_ID,
      name: PROCESS_NAME,
      draft: quotationDocument(),
    });
    await openEditor(page, {
      address: `/processos?processo=${PROCESS_ID}`,
      block: LIST_STEP,
    });
    await selectNode(page, QUOTE_STEP);
    const panel = properties(page);
    await panel.getByLabel('Repetir esta etapa').check();
    await panel
      .getByLabel('Lista de uma etapa anterior')
      .selectOption({ label: `${LIST_STEP}: ${SUPPLIERS_LABEL}` });
    await expect(
      canvas(page).getByTitle('Etapa que se repete, ao mesmo tempo'),
    ).toBeVisible();
    await publish(page, 1);

    const published = processes.find(PROCESS_ID)?.versions[0]?.document;
    const text = JSON.stringify(published);
    expect(text).toContain('"mode":"parallel"');
    expect(text).toContain(
      '"expression":"etapas.listar_fornecedores.fornecedores"',
    );

    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: PROCESS_ID },
    });
    runs.script({
      processId: PROCESS_ID,
      stops: [
        [{ step: LIST_ID, initialValues: { [SUPPLIERS_FIELD_ID]: SUPPLIERS } }],
        [
          {
            step: QUOTE_ID,
            repetition: { instances: SUPPLIERS.map((item) => ({ item })) },
          },
        ],
        [COMPARE_ID],
      ],
    });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await startLinkedProcess({ section, binding: PROCESS_BINDING });
    await completeStep({ page, section, stepName: LIST_STEP });

    const south = `${FIRST}: Papelaria Sul`;
    const house = `${SECOND}: Casa do Papel`;
    const office = `${THIRD}: Escritório Já`;
    for (const instance of [south, house, office]) {
      await expect(instanceStep(section, instance)).toHaveCount(1);
    }
    await answerQuote({ page, section, instance: office, price: '9' });
    await expect(instanceStep(section, office)).toHaveCount(0);
    await answerQuote({ page, section, instance: south, price: '10' });
    await answerQuote({ page, section, instance: house, price: '12' });

    const comparison = await openStepDecision({
      page,
      section,
      stepName: COMPARE_STEP,
    });
    const data = comparison.getByRole('region', { name: 'Dados do processo' });
    await expect(data.getByText(PRICE_LABEL, { exact: true })).toBeVisible();
    await expect(data.getByText('10, 12, 9', { exact: true })).toBeVisible();
  });

  test('uma por candidato, com dois de três que aprovam: a terceira tarefa é dispensada, e o processo segue', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const people = [E2E_PERSON, OTHER_PERSON, THIRD_PERSON];
    startApproval({ board, processes, runs, people });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    const approvals = runStep({ section, name: APPROVAL_STEP });
    await expect(approvals).toHaveCount(3);
    approveElsewhere({
      runs,
      loopCounter: 2,
      personId: OTHER_PERSON.personId,
    });

    const own = approvals.filter({ hasText: FIRST });
    await own.getByRole('button', { name: DECIDE }).click();
    const dialog = decisionDialog({ page, stepName: APPROVAL_STEP });
    await approve(dialog);
    await expect(dialog).toBeHidden();

    await expect(runStep({ section, name: COMPARE_STEP })).toHaveCount(1);
    await expect(approvals).toHaveCount(0);
    expect(approvalTask({ runs, loopCounter: 3 }).state).toBe('superseded');
    await section.getByText('Linha do tempo', { exact: true }).click();
    await expect(section).toContainText(
      `Etapa "${APPROVAL_STEP}": abre 3 instâncias ao mesmo tempo`,
    );
    await expect(section).toContainText(DISMISSED);
    await expect(section).toContainText(
      `Etapa "${APPROVAL_STEP}": a condição de conclusão encerrou a etapa: 2 concluídas e 1 dispensada`,
    );
  });

  test('a decisão que chega depois de a condição encerrar a etapa é recusada, e a janela diz por quê', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    const people = [OTHER_PERSON, THIRD_PERSON, E2E_PERSON];
    startApproval({ board, processes, runs, people });
    await page.goto('/processos/tarefas');
    await page
      .getByRole('button', { name: `Decidir: ${APPROVAL_STEP}` })
      .click();
    const dialog = decisionDialog({ page, stepName: APPROVAL_STEP });
    await expect(dialog.getByText(THIRD, { exact: true })).toBeVisible();

    approveElsewhere({
      runs,
      loopCounter: 1,
      personId: OTHER_PERSON.personId,
    });
    approveElsewhere({
      runs,
      loopCounter: 2,
      personId: THIRD_PERSON.personId,
    });
    await approve(dialog);

    await expect(
      dialog.getByRole('alert').filter({ hasText: TOO_LATE }),
    ).toBeVisible();
  });

  test('uma de cada vez: a segunda instância só abre depois da primeira, e a execução conta as abertas e as encerradas', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    seedPublished({
      board,
      processes,
      runs,
      document: quotationDocument({
        mode: 'sequential',
        source: { kind: 'count', expression: '3' },
      }),
      stops: [
        [{ step: QUOTE_ID, repetition: { instances: [{}, {}, {}] } }],
        [COMPARE_ID],
      ],
    });
    const runId = runs.startOnCard({
      cardId: CARD_ID,
      bindingKey: PROCESS_ID,
    });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await expect(runStep({ section, name: QUOTE_STEP })).toHaveCount(1);

    await answerQuote({ page, section, instance: FIRST, price: '10' });

    await expect(instanceStep(section, SECOND)).toHaveCount(1);
    await expect(runStep({ section, name: QUOTE_STEP })).toHaveCount(1);
    const instances = await openInstances({ page, runId });
    await expect(instances.getByRole('listitem')).toHaveText([SECOND]);
    await expect(
      instances.getByText('1 aberta, 1 encerrada, 3 no total', { exact: true }),
    ).toBeVisible();
    await expect(
      runDiagram(page).getByTitle('Etapa que se repete, uma de cada vez'),
    ).toBeVisible();
  });

  test('a origem que não se calcula abre uma intervenção, e repetir a etapa abre as instâncias', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    seedPublished({
      board,
      processes,
      runs,
      document: quotationDocument({
        mode: 'parallel',
        source: { kind: 'count', expression: 'etapas.pedido.quantidade' },
      }),
      stops: [
        [
          {
            step: QUOTE_ID,
            repetition: { instances: [{}, {}, {}], failure: SOURCE_FAILURE },
          },
        ],
        [COMPARE_ID],
      ],
    });
    const runId = runs.startOnCard({
      cardId: CARD_ID,
      bindingKey: PROCESS_ID,
    });
    expect(runs.world.tasks).toHaveLength(0);

    await page.goto('/processos/intervencoes');
    await page
      .getByRole('button', { name: `Resolver a intervenção de ${QUOTE_STEP}` })
      .click();
    const dialog = page.getByRole('dialog', {
      name: `Resolver: ${QUOTE_STEP}`,
    });
    await expect(dialog).toContainText(SOURCE_CAUSE);
    await expect(dialog).toContainText(SOURCE_FAILURE);
    await dialog.getByRole('button', { name: 'Repetir etapa' }).click();
    await expect(page.getByText('Nenhuma intervenção aberta.')).toBeVisible();

    const instances = await openInstances({ page, runId });
    await expect(instances.getByRole('listitem')).toHaveText([
      FIRST,
      SECOND,
      THIRD,
    ]);
  });
});
