import { expect, type Locator, type Page } from '@playwright/test';

import type { IncidentDetailRecord } from './support/execution/records';
import {
  ACTIVITY_CARD_ID,
  CHECK_STEP,
  REGISTER_STEP,
  seedActivityRun,
  startActivityRun,
} from './support/process-activity';
import { initialProcess, MAIN_PROCESS_ID } from './support/process-documents';
import {
  openEditor,
  properties,
  selectNode,
  toolbar,
} from './support/process-editor-screen';
import { withStepKind } from './support/process-events';
import type {
  SimulationBody,
  SimulationRequest,
} from './support/process-service/records';
import { publish, saveDraft } from './support/process-workspace-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const INCIDENTS_ADDRESS = '/processos/intervencoes';
const ACCEPTED =
  'Resolução registrada. A etapa segue quando o processo aplicar a resolução; a lista lê de novo ao voltar para a aba.';
const ERROR_ID = 'e-recusado';
const ERROR_CODE = 'PED_RECUSADO';
const ERROR_NAME = 'Pedido recusado';
const DECLARATIONS = {
  typeLanguage: 'https://json-schema.org/draft/2020-12/schema',
  itemDefinitions: [],
  errors: [{ id: ERROR_ID, name: ERROR_NAME, errorCode: ERROR_CODE }],
  eventDefinitions: [],
};
const NO_ANSWER: IncidentDetailRecord = {
  code: null,
  message: 'A resposta do ERP não chegou.',
};
const NO_TIMES = { dueIn: null, deadline: null, duration: null, until: null };
const STEP = { step: 'task-1', name: 'Primeira etapa' };
const OPENED = {
  ...STEP,
  type: 'step-opened',
  token: 'token-task-1',
  kind: 'automated-task',
  waiting: 'activity',
};
const WAITING_ACTIVITY = {
  status: 'running',
  finished: false,
  outcome: null,
  applied: 0,
  trail: [{ type: 'process-started' }, OPENED],
  open: [
    {
      ...STEP,
      token: 'token-task-1',
      kind: 'automated-task',
      within: [],
      state: 'pending',
      waiting: 'activity',
      resolution: null,
      choices: [],
      multiple: false,
      exceptions: [],
      fields: [],
      initialValues: {},
      role: null,
      times: NO_TIMES,
    },
  ],
  states: { [STEP.step]: 'active' },
  takenExits: [],
  data: {},
  issues: [],
};
const CAUGHT = {
  status: 'completed',
  finished: true,
  outcome: { kind: 'completed', label: 'Concluído' },
  applied: 1,
  trail: [
    { type: 'process-started' },
    OPENED,
    {
      ...STEP,
      type: 'error-thrown',
      errorCode: ERROR_CODE,
      errorName: ERROR_CODE,
      origin: 'activity',
    },
    {
      ...STEP,
      type: 'error-caught',
      exception: 'boundary',
      exceptionName: 'Recusa',
      errorCode: ERROR_CODE,
    },
  ],
  open: [],
  states: { [STEP.step]: 'done' },
  takenExits: [],
  data: {},
  issues: [],
};

/** A atividade aberta e, informada a falha, o erro capturado pela borda. */
function activitySimulation({ answers }: SimulationRequest): SimulationBody {
  const answered = Array.isArray(answers) && answers.length > 0;
  return answered ? CAUGHT : WAITING_ACTIVITY;
}

/**
 * O processo da base do e2e com o erro declarado, a "Primeira etapa" como tarefa automatizada (a Etapa sem papel não
 * aceita Evento de exceção na borda) e sem versão publicada.
 */
function processWithError() {
  const seed = withStepKind({ seed: initialProcess(), kind: 'automated-task' });
  const draft = { ...seed.draft, declarations: DECLARATIONS };
  return { ...seed, draft, versions: [] };
}

/** Abre, na tela "Intervenções" já aberta, a janela de resolver a etapa. */
async function openResolution(page: Page, step: string): Promise<Locator> {
  await page
    .getByRole('button', { name: `Resolver a intervenção de ${step}` })
    .click();
  const window = page.getByRole('dialog', { name: `Resolver: ${step}` });
  await expect(window).toBeVisible();
  return window;
}

test.describe('processos: eventos de erro no editor', () => {
  test('o fim lança o erro, a borda o captura e a versão publica', async ({
    page,
    processes,
  }) => {
    processes.seed(processWithError());
    await openEditor(page);

    await selectNode(page, 'Fim');
    await properties(page)
      .getByRole('button', { name: 'Adicionar erro' })
      .click();
    await properties(page)
      .getByRole('combobox', { name: 'Erro 1' })
      .selectOption(ERROR_ID);
    await selectNode(page, STEP.name);
    await properties(page)
      .getByRole('button', { name: 'Adicionar evento de exceção' })
      .click();
    await properties(page)
      .getByRole('button', { name: 'Adicionar erro' })
      .click();
    await properties(page)
      .getByRole('combobox', { name: 'Erro 1' })
      .selectOption(ERROR_ID);
    await saveDraft(page);

    await expect
      .poll(() => {
        const draft = processes.draftText(MAIN_PROCESS_ID);
        return draft.split(`"errorRef":"${ERROR_ID}"`).length - 1;
      })
      .toBe(2);
    await publish(page, 1);
    await expect
      .poll(() => processes.versionNumbers(MAIN_PROCESS_ID))
      .toEqual([1]);
  });

  test('a simulação informa a falha da atividade e mostra o erro capturado', async ({
    page,
    processes,
  }) => {
    processes.seed(processWithError());
    processes.answerSimulation(activitySimulation);
    await openEditor(page);

    await toolbar(page).getByRole('button', { name: 'Simular' }).click();
    const simulation = page.getByRole('dialog', { name: 'Simular o processo' });
    await simulation.getByText('Falha da atividade').click();
    await simulation.getByLabel('Código da falha').fill(ERROR_CODE);
    await simulation.getByRole('button', { name: 'Informar falha' }).click();

    const trail = simulation.getByRole('list', { name: 'Trilha' });
    await expect(trail).toContainText(
      `${STEP.name}: erro ${ERROR_CODE} lançado pela atividade.`,
    );
    await expect(trail).toContainText(
      `${STEP.name}: erro ${ERROR_CODE} capturado pela borda Recusa.`,
    );
  });
});

test.describe('processos: intervenções de erro', () => {
  test.beforeEach(({ board, processes, runs }) => {
    seedActivityRun({ board, processes, runs });
  });

  test('o erro sem captura aparece com o código e a pessoa encerra o caminho', async ({
    page,
    runs,
  }) => {
    const { runId, activationId } = startActivityRun({ runs });
    const incident = runs.throwUncaughtError({
      runId,
      activationId,
      step: 'refused',
      stepName: 'Recusado',
      errorName: ERROR_NAME,
      errorCode: ERROR_CODE,
    });
    await page.goto(INCIDENTS_ADDRESS);
    await expect(
      page.getByRole('table', { name: 'Intervenções abertas' }),
    ).toContainText(
      `O erro "${ERROR_NAME}" não foi capturado. Código: ${ERROR_CODE}.`,
    );

    const window = await openResolution(page, 'Recusado');
    await window.getByRole('button', { name: 'Encerrar caminho' }).click();

    await expect(page.getByText(ACCEPTED)).toBeVisible();
    expect(
      runs.incidentById({ runId, incidentId: incident.incidentId }).state,
    ).toBe('resolved');
    expect(runs.openStepNames(ACTIVITY_CARD_ID)).not.toContain('Recusado');
  });

  test('o efeito incerto registrado como falha vira a atividade que falhou', async ({
    page,
    runs,
  }) => {
    const { runId, activationId } = startActivityRun({ runs });
    runs.activities.fail({
      runId,
      activationId,
      cause: 'uncertain-effect',
      detail: NO_ANSWER,
      acceptsFailure: true,
    });
    await page.goto(INCIDENTS_ADDRESS);

    const window = await openResolution(page, REGISTER_STEP);
    await window
      .getByLabel('O que fazer')
      .selectOption({ label: 'Registrar como falha' });
    await window.getByRole('button', { name: 'Registrar falha' }).click();

    await expect(page.getByText(ACCEPTED)).toBeVisible();
    expect(
      runs.world.incidents
        .filter((incident) => incident.state === 'open')
        .map((incident) => [incident.cause, incident.detail?.code]),
    ).toEqual([['activity-failed', 'effect_uncertain']]);
    expect(runs.openStepNames(ACTIVITY_CARD_ID)).not.toContain(CHECK_STEP);
  });
});
