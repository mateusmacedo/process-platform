import { expect, type Locator, type Page } from '@playwright/test';

import type { IncidentDetailRecord } from './support/execution/records';
import {
  ACTIVITY_CARD,
  ACTIVITY_CARD_ID,
  BODY_LABEL,
  CHECK_STEP,
  effectKeyOf,
  ORDER_BODY,
  REGISTER_ID,
  REGISTER_STEP,
  STATUS_LABEL,
  seedActivityRun,
  startActivityRun,
  startedEffectKeys,
} from './support/process-activity';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const INCIDENTS_ADDRESS = '/processos/intervencoes';
const ACCEPTED =
  'Resolução registrada. A etapa segue quando o processo aplicar a resolução; a lista lê de novo ao voltar para a aba.';
const UNCERTAIN_CAUSE =
  'Não se sabe se o efeito aconteceu: confira no destino antes de repetir.';
const SECRET_MISSING_CAUSE =
  'A atividade automática falhou e não será repetida sozinha. A conexão não tem o segredo configurado.';
const REPEAT_ACKNOWLEDGEMENT = 'Entendo que o efeito pode acontecer duas vezes';
const NO_ANSWER: IncidentDetailRecord = {
  code: null,
  message: 'A resposta do ERP não chegou.',
};
const SECRET_MISSING: IncidentDetailRecord = {
  code: 'secret_missing',
  message: 'O segredo da conexão não está configurado.',
};

function incidentRow(page: Page): Locator {
  return page
    .getByRole('table', { name: 'Intervenções abertas' })
    .getByRole('row')
    .filter({ hasText: REGISTER_STEP });
}

/** Abre, na tela "Intervenções" já aberta, a janela de resolver a etapa da atividade. */
async function openResolution(page: Page): Promise<Locator> {
  await page
    .getByRole('button', {
      name: `Resolver a intervenção de ${REGISTER_STEP}`,
    })
    .click();
  const dialog = page.getByRole('dialog', {
    name: `Resolver: ${REGISTER_STEP}`,
  });
  await expect(dialog).toBeVisible();
  return dialog;
}

test.beforeEach(({ board, processes, runs }) => {
  seedActivityRun({ board, processes, runs });
});

test.describe('processos: intervenções da atividade automática', () => {
  test('o efeito incerto aparece em "Intervenções", e confirmar o resultado leva os valores ao processo', async ({
    page,
    runs,
  }) => {
    const { runId, activationId } = startActivityRun({ runs });
    const incident = runs.activities.fail({
      runId,
      activationId,
      cause: 'uncertain-effect',
      detail: NO_ANSWER,
    });
    await page.goto(INCIDENTS_ADDRESS);

    await expect(incidentRow(page)).toContainText(UNCERTAIN_CAUSE);
    await expect(incidentRow(page)).toContainText(ACTIVITY_CARD);
    const dialog = await openResolution(page);
    await dialog.getByLabel('O que fazer').selectOption({
      label: 'Confirmar o resultado',
    });
    await dialog.getByRole('button', { name: 'Confirmar resultado' }).click();

    await expect(dialog.getByRole('alert')).toContainText(STATUS_LABEL);
    await dialog.getByLabel(STATUS_LABEL).fill('201');
    await dialog.getByLabel(BODY_LABEL).fill(ORDER_BODY);
    await dialog.getByRole('button', { name: 'Confirmar resultado' }).click();

    await expect(page.getByText(ACCEPTED)).toBeVisible();
    expect(
      runs.incidentById({ runId, incidentId: incident.incidentId }).state,
    ).toBe('resolved');
    expect(runs.openStepNames(ACTIVITY_CARD_ID)).toEqual([CHECK_STEP]);
    const requested = runs.world
      .timeline(runId)
      .find((entry) => entry.type === 'run.incident-resolution-requested.v1');
    expect(requested?.body).toMatchObject({
      kind: 'confirm',
      values: { status: 201, body: ORDER_BODY },
    });
    expect(runs.world.run(runId).data[REGISTER_ID]?.values).toEqual({
      status: 201,
      body: ORDER_BODY,
    });
  });

  test('repetir a atividade do efeito incerto exige a marca de confirmação e chama a atividade de novo', async ({
    page,
    runs,
  }) => {
    const { runId, activationId } = startActivityRun({ runs });
    const incident = runs.activities.fail({
      runId,
      activationId,
      cause: 'uncertain-effect',
      detail: NO_ANSWER,
    });
    await page.goto(INCIDENTS_ADDRESS);
    const dialog = await openResolution(page);
    await dialog.getByLabel('O que fazer').selectOption({
      label: 'Repetir a etapa',
    });
    const repeat = dialog.getByRole('button', { name: 'Repetir etapa' });

    await expect(repeat).toBeDisabled();
    await dialog.getByLabel(REPEAT_ACKNOWLEDGEMENT).check();
    await repeat.click();

    await expect(page.getByText(ACCEPTED)).toBeVisible();
    expect(
      runs.incidentById({ runId, incidentId: incident.incidentId }).state,
    ).toBe('resolved');
    expect(startedEffectKeys({ runs, runId })).toEqual([
      expect.stringMatching(/\/2$/),
      effectKeyOf({ runs, runId, activationId, attempt: 1 }),
    ]);
    expect(
      runs.world.run(runId).activations.map((activation) => activation.waiting),
    ).toEqual(['activity']);
  });

  test('a falha da atividade sem o segredo da conexão mostra o motivo', async ({
    page,
    runs,
  }) => {
    const { runId, activationId } = startActivityRun({ runs });
    runs.activities.fail({
      runId,
      activationId,
      cause: 'activity-failed',
      detail: SECRET_MISSING,
    });
    await page.goto(INCIDENTS_ADDRESS);

    await expect(incidentRow(page)).toContainText(SECRET_MISSING_CAUSE);
    const dialog = await openResolution(page);
    await expect(dialog).toContainText(SECRET_MISSING_CAUSE);
    await expect(dialog.getByLabel('O que fazer').locator('option')).toHaveText(
      ['Repetir a etapa', 'Pular a etapa', 'Confirmar o resultado'],
    );
    const opened = runs.world
      .timeline(runId)
      .find((entry) => entry.type === 'run.incident-opened.v1');
    expect(opened?.body).toMatchObject({
      cause: 'activity-failed',
      detail: SECRET_MISSING,
    });
  });
});
