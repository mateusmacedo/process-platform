import { expect } from '@playwright/test';

import { openBoard } from './support/board-screen';
import { seedBinding } from './support/board-setup';
import { openCardProcess } from './support/card-process-screen';
import { seedActivityRun, startActivityRun } from './support/process-activity';
import { MAIN_PROCESS_ID } from './support/process-documents';
import {
  openBlock,
  openEditor,
  properties,
  selectNode,
  toolbar,
} from './support/process-editor-screen';
import {
  EVENT_STEP,
  openStepSimulation,
  processWithEvents,
  withStepKind,
} from './support/process-events';
import {
  CLOSE_ID,
  CLOSE_STEP,
  LISTEN_ID,
  LISTEN_STEP,
  LISTENING_PROCESS_ID,
  listeningProcess,
  NOTICE_BOUNDARY,
  PAID_SIGNAL,
  SEPARATE_ID,
  SEPARATE_STEP,
  STOP_BOUNDARY,
  STOP_SIGNAL,
} from './support/process-listening';
import { dialog, publish, saveDraft } from './support/process-workspace-screen';
import { openCurrentStep } from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const SIGNAL = 'pedido-pago';
const DECLARATIONS = { signals: [{ id: 's-pago', name: SIGNAL }] };
const BLOCKS = [
  {
    id: 'avisar',
    type: 'throw-event',
    position: { x: 320, y: 120 },
    data: { label: 'Avisar pagamento' },
  },
  {
    id: 'esperar',
    type: 'wait-event',
    position: { x: 320, y: 280 },
    data: { label: 'Esperar pagamento' },
  },
];

test.describe('processos: sinais no editor', () => {
  test('o sinal criado nas definições é lançado por um bloco e recebido por outro', async ({
    page,
    processes,
  }) => {
    processes.seed(processWithEvents({}, BLOCKS));
    await openEditor(page);
    await page.getByRole('button', { name: /^Definições/ }).click();
    const window = dialog(page, 'Definições do processo');
    await window.getByRole('tab', { name: 'Sinais' }).click();
    await window.getByRole('button', { name: 'Novo sinal' }).click();
    await window.getByLabel('Nome', { exact: true }).fill(SIGNAL);
    await window.getByRole('button', { name: 'Fechar' }).click();

    for (const block of ['Avisar pagamento', 'Esperar pagamento']) {
      await selectNode(page, block);
      await properties(page)
        .getByRole('button', { name: 'Adicionar sinal' })
        .click();
      await properties(page)
        .getByRole('combobox', { name: 'Sinal 1' })
        .selectOption({ label: SIGNAL });
    }
    await saveDraft(page);

    await expect
      .poll(() => {
        const draft = processes.draftText(MAIN_PROCESS_ID);
        return draft.split('"signalRef"').length - 1;
      })
      .toBe(2);
  });

  test('o sinal na borda da tarefa de uma pessoa abre um caminho a mais, e a versão publica', async ({
    page,
    processes,
  }) => {
    const seed = processWithEvents(DECLARATIONS);
    processes.seed(withStepKind({ seed, kind: 'human-task' }));
    const panel = await openBlock({ page, label: EVENT_STEP.name });
    await panel
      .getByRole('button', { name: 'Adicionar evento de borda' })
      .click();
    await panel.getByRole('button', { name: 'Adicionar sinal' }).click();
    await panel
      .getByRole('combobox', { name: 'Sinal 1' })
      .selectOption({ label: SIGNAL });
    await panel.getByLabel(/^Interrompe a atividade/).uncheck();
    await saveDraft(page);

    const draft = processes.draftText(MAIN_PROCESS_ID);
    expect(draft).toContain('"signalRef":"s-pago"');
    expect(draft).toContain('"interrupting":false');
    await publish(page, 1);
  });

  test('a simulação entrega o sinal à etapa que o escuta', async ({
    page,
    processes,
  }) => {
    processes.seed(processWithEvents(DECLARATIONS));
    processes.answerSimulation(
      openStepSimulation({
        kind: 'automated-task',
        opened: [
          {
            type: 'subscription-opened',
            step: EVENT_STEP.step,
            token: 'token-task-1',
            signalName: SIGNAL,
          },
        ],
        answered: [
          {
            ...EVENT_STEP,
            type: 'signal-caught',
            exception: 'boundary',
            exceptionName: 'Pago',
            signalName: SIGNAL,
            interrupting: true,
          },
        ],
      }),
    );
    await openEditor(page);

    await toolbar(page).getByRole('button', { name: 'Simular' }).click();
    const simulation = page.getByRole('dialog', { name: 'Simular o processo' });
    await simulation.getByText('Sinal recebido').click();
    await expect(simulation.getByLabel('Nome do sinal')).toHaveValue(SIGNAL);
    await simulation.getByRole('button', { name: 'Informar sinal' }).click();

    await expect(
      simulation.getByRole('list', { name: 'Trilha' }),
    ).toContainText(
      `${EVENT_STEP.name}: sinal ${SIGNAL} capturado, pela borda Pago.`,
    );
  });
});

test.describe('processos: sinais na execução', () => {
  test.beforeEach(({ board, processes, runs }) => {
    seedActivityRun({ board, processes, runs });
  });

  test('a linha do tempo do cartão diz o sinal lançado e o capturado', async ({
    page,
    runs,
  }) => {
    const { runId } = startActivityRun({ runs });
    const run = runs.world.run(runId);
    const step = { runId, step: 'register', stepName: 'Registrar' };
    runs.world.record({
      run,
      type: 'run.signal-thrown.v1',
      body: { ...step, signalName: SIGNAL, values: {} },
    });
    runs.world.record({
      run,
      type: 'run.signal-caught.v1',
      body: {
        ...step,
        signalName: SIGNAL,
        exception: 'boundary',
        exceptionName: 'Pago',
        interrupting: false,
      },
    });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: 'Item 4' });
    await section.getByText('Linha do tempo', { exact: true }).click();

    await expect(section).toContainText(
      `Sinal "${SIGNAL}" lançado na etapa "Registrar"`,
    );
    await expect(section).toContainText(
      `Sinal "${SIGNAL}" capturado pela borda "Pago" na etapa "Registrar", sem interromper a atividade`,
    );
  });
});

test.describe('processos: sinais que a execução escuta', () => {
  test.beforeEach(({ board, processes }) => {
    processes.seed(listeningProcess());
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: LISTENING_PROCESS_ID },
    });
  });

  test('o painel da etapa diz os sinais das bordas dela, com o nome e se interrompem', async ({
    page,
    runs,
  }) => {
    runs.script({
      processId: LISTENING_PROCESS_ID,
      stops: [[SEPARATE_ID], [CLOSE_ID]],
    });
    const runId = runs.startOnCard({
      cardId: 'item-4',
      bindingKey: LISTENING_PROCESS_ID,
    });
    await page.goto(`/processos/execucao?run=${runId}`);
    const panel = await openCurrentStep({ page, step: SEPARATE_STEP });

    await expect(
      panel.getByRole('region', { name: 'Sinal' }).getByRole('listitem'),
    ).toHaveText([
      `Aguarda o sinal "${STOP_SIGNAL}" pela borda "${STOP_BOUNDARY}", que interrompe a atividade.`,
      `Aguarda qualquer sinal pela borda "${NOTICE_BOUNDARY}", sem interromper a atividade.`,
    ]);
  });

  test('a espera diz os sinais que aceita, e a etapa seguinte, que não escuta, fica sem a seção', async ({
    page,
    runs,
  }) => {
    runs.script({
      processId: LISTENING_PROCESS_ID,
      stops: [[{ step: LISTEN_ID, wait: { kind: 'signal' } }], [CLOSE_ID]],
    });
    const runId = runs.startOnCard({
      cardId: 'item-4',
      bindingKey: LISTENING_PROCESS_ID,
    });
    await page.goto(`/processos/execucao?run=${runId}`);
    const listening = await openCurrentStep({ page, step: LISTEN_STEP });
    const signals = listening.getByRole('region', { name: 'Sinal' });
    await expect(signals).toContainText(`Aguarda o sinal "${PAID_SIGNAL}".`);
    await expect(signals).toContainText(`Aguarda o sinal "${STOP_SIGNAL}".`);

    runs.signalElsewhere({
      runId,
      activationId: runs.activationIdOf({ runId, stepName: LISTEN_STEP }),
      eventName: PAID_SIGNAL,
    });
    await page.reload();
    const closing = await openCurrentStep({ page, step: CLOSE_STEP });

    await expect(closing.getByRole('region', { name: 'Sinal' })).toHaveCount(0);
  });
});

test.describe('integrações: publicar sinal', () => {
  test('a entrada que publica sinal não pede quadro e não leva alvo ao serviço', async ({
    page,
    integration,
  }) => {
    await page.goto('/administracao/integracoes');
    await page.getByRole('tab', { name: 'Entradas' }).click();
    await page.getByRole('button', { name: 'Nova integração' }).click();
    const window = dialog(page, 'Nova integração de entrada');
    await window.getByLabel('Nome').fill('Pagamentos');
    await window.getByLabel('Tipo').selectOption({ label: 'Publica sinal' });
    await expect(window.getByLabel('Quadro')).toHaveCount(0);
    await window.getByRole('button', { name: 'Criar integração' }).click();

    await expect(
      page.getByRole('region', { name: 'Credencial de "Pagamentos"' }),
    ).toContainText('"signalName"');
    expect(integration.inbound.all()[0]).toMatchObject({
      kind: 'PUBLISH_SIGNAL',
      target: null,
    });
  });
});
