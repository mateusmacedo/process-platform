import { expect, type Locator, type Page } from '@playwright/test';
import { openBoard } from './support/board-screen';
import { OTHER_PERSON } from './support/board-service/baseline';
import {
  openCardProcess,
  runStep,
  situationTitle,
} from './support/card-process-screen';
import { HTTP_ACTIVITY_TITLE } from './support/process-activity';
import {
  CANCEL_BOUNDARY,
  CANCEL_MESSAGE,
  CHECK_STEP,
  ORDER_MESSAGE,
  RECEIVE_ID,
  RECEIVE_STEP,
  REGISTER_ID,
  REGISTER_STEP,
  seedMessagesProcess,
  startMessagesRun,
} from './support/process-messages';
import { dialog } from './support/process-workspace-screen';
import {
  expectCurrentStep,
  openCurrentStep,
} from './support/run-diagram-screen';
import { memberSession, test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const DUE_AT = '2026-12-22T09:30:00Z';
const REGISTERED =
  'Mensagem registrada. A etapa segue quando o processo aplicar a mensagem.';
const NOT_WAITING =
  'A etapa não espera mais esta mensagem. Atualize a tela para ver a situação atual.';

test.describe('processos: mensagens na execução', () => {
  test.beforeEach(({ board, processes }) => {
    seedMessagesProcess({ board, processes });
  });

  interface StepMessagesParams {
    readonly page: Page;
    readonly runId: string;
    readonly step: string;
  }

  /** A seção "Mensagem" do painel da etapa em curso, na tela da execução. */
  async function stepMessages({ page, runId, step }: StepMessagesParams) {
    await page.goto(`/processos/execucao?run=${runId}`);
    const panel = await openCurrentStep({ page, step });
    return panel.getByRole('region', { name: 'Mensagem' });
  }

  interface RegisterParams {
    readonly page: Page;
    readonly messages: Locator;
    readonly name: string;
  }

  async function openRegistration({ page, messages, name }: RegisterParams) {
    await messages
      .getByRole('button', { name: `Registrar mensagem ${name}` })
      .click();
    return dialog(page, 'Registrar mensagem');
  }

  const confirm = (window: Locator) =>
    window.getByRole('button', { name: 'Registrar mensagem' }).click();

  test('a pessoa registra a mensagem com os dados, e a execução segue', async ({
    page,
    runs,
  }) => {
    const runId = startMessagesRun({ runs, at: RECEIVE_ID });
    const messages = await stepMessages({ page, runId, step: RECEIVE_STEP });
    await expect(messages).toContainText(
      `Aguarda a mensagem "${ORDER_MESSAGE}".`,
    );

    const window = await openRegistration({
      page,
      messages,
      name: ORDER_MESSAGE,
    });
    await window.getByLabel('Número (obrigatório)').fill('7');
    await window.getByLabel('Cliente').fill('Ana');
    await confirm(window);

    await expect(page.getByText(REGISTERED)).toBeVisible();
    await expectCurrentStep({ page, step: CHECK_STEP });
    const requested = runs.world
      .timeline(runId)
      .find((entry) => entry.type === 'run.message-requested.v1');
    expect(requested?.body).toMatchObject({
      messageName: ORDER_MESSAGE,
      values: { numero: 7, cliente: 'Ana' },
    });
  });

  test('a mensagem da borda cancela a atividade, e a linha do tempo diz que o efeito pode ter ocorrido', async ({
    page,
    runs,
  }) => {
    const runId = startMessagesRun({ runs, at: REGISTER_ID });
    const messages = await stepMessages({ page, runId, step: REGISTER_STEP });
    await expect(messages).toContainText(
      `Aguarda a mensagem "${CANCEL_MESSAGE}" pela borda "${CANCEL_BOUNDARY}", que interrompe a atividade.`,
    );

    await confirm(
      await openRegistration({ page, messages, name: CANCEL_MESSAGE }),
    );
    await expectCurrentStep({ page, step: CHECK_STEP });
    await page.getByText('Linha do tempo', { exact: true }).click();

    const content = page.getByRole('main');
    await expect(content).toContainText(
      `Mensagem "${CANCEL_MESSAGE}" capturada pela borda "${CANCEL_BOUNDARY}" na etapa "${REGISTER_STEP}", interrompendo a atividade`,
    );
    await expect(content).toContainText(
      `Atividade "${HTTP_ACTIVITY_TITLE}" da etapa "${REGISTER_STEP}" cancelada pela mensagem "${CANCEL_MESSAGE}", na borda "${CANCEL_BOUNDARY}": o efeito dela pode ter ocorrido`,
    );
  });

  test('a etapa que já recebeu a mensagem recusa o registro, e a janela explica', async ({
    page,
    runs,
  }) => {
    const runId = startMessagesRun({ runs, at: RECEIVE_ID });
    const messages = await stepMessages({ page, runId, step: RECEIVE_STEP });
    const window = await openRegistration({
      page,
      messages,
      name: ORDER_MESSAGE,
    });
    await window.getByLabel('Número (obrigatório)').fill('7');
    runs.messageElsewhere({
      runId,
      activationId: runs.activationIdOf({ runId, stepName: RECEIVE_STEP }),
      messageName: ORDER_MESSAGE,
    });

    await confirm(window);

    await expect(window.getByRole('alert')).toHaveText(NOT_WAITING);
  });

  test('sem executions:manage, a etapa só informa a mensagem que espera', async ({
    page,
    runs,
    signIn,
  }) => {
    const runId = startMessagesRun({ runs, at: RECEIVE_ID });
    await signIn(
      memberSession({
        person: OTHER_PERSON,
        permissions: ['boards:read', 'executions:read'],
      }),
    );

    const messages = await stepMessages({ page, runId, step: RECEIVE_STEP });

    await expect(messages).toContainText(
      `Aguarda a mensagem "${ORDER_MESSAGE}".`,
    );
    await expect(messages.getByRole('button')).toHaveCount(0);
  });

  test('o cartão diz a mensagem que a etapa espera e o prazo', async ({
    page,
    runs,
  }) => {
    startMessagesRun({ runs, at: RECEIVE_ID, dueAt: DUE_AT });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: 'Item 4' });

    await expect(
      situationTitle(section, 'Aguardando uma mensagem'),
    ).toBeVisible();
    await expect(section).toContainText(
      `A etapa "${RECEIVE_STEP}" espera a mensagem "${ORDER_MESSAGE}".`,
    );
    await expect(
      runStep({ section, name: RECEIVE_STEP }).locator(
        `time[datetime="${DUE_AT}"]`,
      ),
    ).toBeVisible();
  });
});
