import { expect } from '@playwright/test';

import { announcement, openBoard } from './support/board-screen';
import { seedBinding } from './support/board-setup';
import {
  completeStep,
  openCardProcess,
  runStep,
  situationTitle,
} from './support/card-process-screen';
import {
  EVENT_ID,
  EVENT_STEP,
  PAYMENT_EVENT,
  PREPARE_ID,
  PREPARE_STEP,
  SHIP_ID,
  SHIP_STEP,
  WAITS_PROCESS_ID,
  waitsProcess,
} from './support/process-waits';
import { expectCurrentStep, runDiagram } from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const CARD = 'Item 4';
const CARD_ID = 'item-4';
const DUE_AT = '2026-12-22T09:30:00Z';
const REGISTERED =
  'Sinal registrado. A etapa segue quando o processo aplicar o sinal.';
const NOT_WAITING =
  'A etapa não espera mais este evento. Atualize a tela para ver a situação atual.';

test.describe('processos: sinal da espera por evento', () => {
  test.beforeEach(({ board, processes }) => {
    processes.seed(waitsProcess());
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: WAITS_PROCESS_ID },
    });
  });

  test('o cartão registra o sinal da etapa que espera o evento, e a execução segue com o recibo', async ({
    page,
    runs,
  }) => {
    runs.script({
      processId: WAITS_PROCESS_ID,
      stops: [
        [PREPARE_ID],
        [{ step: EVENT_ID, wait: { kind: 'signal', dueAt: DUE_AT } }],
        [SHIP_ID],
      ],
    });
    const runId = runs.startOnCard({
      cardId: CARD_ID,
      bindingKey: WAITS_PROCESS_ID,
    });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await completeStep({ page, section, stepName: PREPARE_STEP });

    await expect(situationTitle(section, 'Aguardando um sinal')).toBeVisible();
    await expect(section).toContainText(
      `A etapa "${EVENT_STEP}" espera o evento "${PAYMENT_EVENT}".`,
    );
    await expect(section.getByText('Prazo do sinal:')).toBeVisible();
    const step = runStep({ section, name: EVENT_STEP });
    await expect(step).toContainText(`Espera o evento "${PAYMENT_EVENT}".`);
    await expect(step.locator(`time[datetime="${DUE_AT}"]`)).toBeVisible();
    await step.getByRole('button', { name: 'Registrar sinal' }).click();
    const dialog = page.getByRole('dialog', { name: 'Registrar sinal' });
    await expect(dialog).toContainText(`Evento esperado: ${PAYMENT_EVENT}`);
    await dialog.getByRole('button', { name: 'Registrar sinal' }).click();

    await expect(announcement(page)).toHaveText(REGISTERED);
    await expect(dialog).toBeHidden();
    await expect(
      situationTitle(section, 'Aguardando sua decisão'),
    ).toBeVisible();
    await expect(
      runStep({ section, name: SHIP_STEP }).getByRole('button', {
        name: 'Decidir a etapa',
      }),
    ).toBeVisible();
    await expect(runStep({ section, name: EVENT_STEP })).toHaveCount(0);
    expect(runs.timelineTypes(runId)).toEqual(
      expect.arrayContaining([
        'run.signal-wait-started.v1',
        'run.signal-requested.v1',
        'run.step-decided.v1',
      ]),
    );
    const requested = runs.world
      .timeline(runId)
      .find((entry) => entry.type === 'run.signal-requested.v1');
    expect(requested?.body).toMatchObject({
      runId,
      activationId: expect.any(String),
      eventName: PAYMENT_EVENT,
    });
  });

  test('na execução, o painel do bloco registra o sinal da etapa', async ({
    page,
    runs,
  }) => {
    runs.script({
      processId: WAITS_PROCESS_ID,
      stops: [[{ step: EVENT_ID, wait: { kind: 'signal' } }], [SHIP_ID]],
    });
    const runId = runs.startOnCard({
      cardId: CARD_ID,
      bindingKey: WAITS_PROCESS_ID,
    });
    await page.goto(`/processos/execucao?run=${runId}`);
    await expectCurrentStep({ page, step: EVENT_STEP });
    await runDiagram(page)
      .getByLabel(new RegExp(`${EVENT_STEP}.*, etapa atual$`))
      .click();
    const panel = page.getByRole('complementary', { name: EVENT_STEP });
    const signals = panel.getByRole('region', { name: 'Sinal' });
    await expect(signals).toContainText(`Espera o evento "${PAYMENT_EVENT}".`);

    await signals.getByRole('button', { name: 'Registrar sinal' }).click();
    await page
      .getByRole('dialog', { name: 'Registrar sinal' })
      .getByRole('button', { name: 'Registrar sinal' })
      .click();

    await expect(page.getByText(REGISTERED)).toBeVisible();
    await expectCurrentStep({ page, step: SHIP_STEP });
    expect(runs.timelineTypes(runId)).toContain('run.signal-requested.v1');
  });

  test('a etapa que já recebeu o sinal por outra pessoa recusa o registro, e a janela explica', async ({
    page,
    runs,
  }) => {
    runs.script({
      processId: WAITS_PROCESS_ID,
      stops: [[{ step: EVENT_ID, wait: { kind: 'signal' } }], [SHIP_ID]],
    });
    const runId = runs.startOnCard({
      cardId: CARD_ID,
      bindingKey: WAITS_PROCESS_ID,
    });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await runStep({ section, name: EVENT_STEP })
      .getByRole('button', { name: 'Registrar sinal' })
      .click();
    const dialog = page.getByRole('dialog', { name: 'Registrar sinal' });
    runs.signalElsewhere({
      runId,
      activationId: runs.activationIdOf({ runId, stepName: EVENT_STEP }),
      eventName: PAYMENT_EVENT,
    });

    await dialog.getByRole('button', { name: 'Registrar sinal' }).click();

    await expect(dialog.getByRole('alert')).toHaveText(NOT_WAITING);
    expect(
      runs
        .timelineTypes(runId)
        .filter((type) => type === 'run.signal-requested.v1'),
    ).toHaveLength(1);
  });
});
