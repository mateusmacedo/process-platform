import { expect, type Page } from '@playwright/test';

import type { AssistanceWorld } from './support/assistance-service/assistance-world';
import {
  D01_BLOCKS,
  D01_CONNECTIONS,
  D01_FIRST_ROUND,
  D01_REFUSAL_ANSWER,
  D01_REFUSAL_QUESTION,
  D01_SECOND_ROUND,
  D01_TEXT,
  D01_THRESHOLD_ANSWER,
  D01_THRESHOLD_QUESTION,
  D01_UNDERSTANDING,
  D01_WHOLE_PROCESS,
} from './support/process-description/d01-parts';
import { pendingAssignees } from './support/process-description/pending-assignees';
import {
  applyButton,
  connections,
  deliverOneByOne,
  deliverRound,
  describePanel,
  descriptionField,
  proposal,
  startDescribedProcess,
  waitForRequest,
} from './support/process-description/screen';
import { nodes } from './support/process-editor-screen';
import { publishButton, saveDraft } from './support/process-workspace-screen';
import type { RealtimeChannelFake } from './support/realtime/realtime-channel';
import { E2E_WORKSPACE, test } from './support/session-test';

const ROUND_WITHOUT_QUESTION = D01_FIRST_ROUND.slice(0, -1);
const EXHAUSTED_SPEND = {
  spendLimitMicrosUsd: 50_000_000,
  spendCommittedMicrosUsd: 50_000_000,
  spendMonth: '2026-12',
};

interface DescribeParams {
  readonly page: Page;
  readonly assistance: AssistanceWorld;
  readonly realtime: RealtimeChannelFake;
}

async function describeTheCase({ page, assistance, realtime }: DescribeParams) {
  await startDescribedProcess(page);
  await descriptionField(page).fill(D01_TEXT);
  await page.getByRole('button', { name: 'Gerar proposta' }).click();
  await waitForRequest({ assistance, realtime, count: 1 });
}

async function answerQuestion(page: Page, answer: string) {
  const question = page.getByRole('region', { name: 'Pergunta' });
  await question.getByLabel('Outra resposta').fill(answer);
  await question.getByRole('button', { name: 'Responder' }).click();
}

/** As duas lacunas do caso, respondidas, até o processo inteiro proposto. */
async function reachWholeProposal({
  page,
  assistance,
  realtime,
}: DescribeParams) {
  await describeTheCase({ page, assistance, realtime });
  await deliverRound({ page, assistance, parts: D01_FIRST_ROUND });
  await expect(page.getByText(D01_THRESHOLD_QUESTION)).toBeVisible();
  await answerQuestion(page, D01_THRESHOLD_ANSWER);

  await waitForRequest({ assistance, realtime, count: 2 });
  await deliverRound({
    page,
    assistance,
    parts: D01_SECOND_ROUND,
    previous: D01_FIRST_ROUND,
  });
  await expect(page.getByText(D01_REFUSAL_QUESTION)).toBeVisible();
  await answerQuestion(page, D01_REFUSAL_ANSWER);

  await waitForRequest({ assistance, realtime, count: 3 });
  await deliverRound({
    page,
    assistance,
    parts: D01_WHOLE_PROCESS,
    previous: D01_SECOND_ROUND,
  });
}

test.describe('descrever processo', () => {
  test.use({ viewport: { width: 1600, height: 1000 } });

  test.beforeEach(({ assistance }) => {
    assistance.seedSettings(E2E_WORKSPACE.id, {
      enabled: true,
      provider: 'anthropic',
    });
  });

  test('D-01: responde as lacunas, vê a proposta crescer, aplica, desfaz de uma vez e não publica sem responsável', async ({
    page,
    assistance,
    processes,
    realtime,
  }) => {
    processes.answerValidation(pendingAssignees);
    await reachWholeProposal({ page, assistance, realtime });

    expect(assistance.suggestions.latest().request.answers).toEqual([
      { question: D01_THRESHOLD_QUESTION, answer: D01_THRESHOLD_ANSWER },
      { question: D01_REFUSAL_QUESTION, answer: D01_REFUSAL_ANSWER },
    ]);
    const { id, request } = assistance.suggestions.latest();
    await expect(applyButton(page)).toBeEnabled();
    await expect(nodes(page)).toHaveCount(D01_BLOCKS);
    for (const node of await nodes(page).all()) {
      await expect(node).toBeInViewport();
    }
    await applyButton(page).click();

    await expect(describePanel(page)).toHaveCount(0);
    await expect(nodes(page)).toHaveCount(D01_BLOCKS);
    await expect(connections(page)).toHaveCount(D01_CONNECTIONS);
    await expect
      .poll(() => assistance.suggestions.resolutions())
      .toContainEqual({ suggestionId: id, resolution: 'applied' });

    await page.getByRole('button', { name: 'Desfazer' }).click();
    await expect(nodes(page)).toHaveCount(0);
    await expect(connections(page)).toHaveCount(0);

    await page.getByRole('button', { name: 'Refazer' }).click();
    await expect(nodes(page)).toHaveCount(D01_BLOCKS);
    await saveDraft(page);
    await expect
      .poll(() => processes.draftText(request.base.processId ?? ''))
      .toContain('"candidates":[]');
    await expect(publishButton(page)).toBeDisabled();
    await expect(publishButton(page)).toHaveAccessibleDescription(
      'Corrija os 3 erros do processo para publicar.',
    );
  });

  test('parar fica com o que já chegou, e isso pode ser aplicado', async ({
    page,
    assistance,
    realtime,
  }) => {
    await describeTheCase({ page, assistance, realtime });
    const untilTheFirstConnection = D01_WHOLE_PROCESS.slice(0, 4);
    await deliverOneByOne({
      page,
      assistance,
      parts: untilTheFirstConnection,
    });

    await page
      .getByRole('button', { name: 'Parar e ficar com o que existe' })
      .click();

    await expect(
      describePanel(page).getByText('Parado: a proposta está incompleta.'),
    ).toBeVisible();
    await applyButton(page).click();
    await expect(describePanel(page)).toHaveCount(0);
    await expect(nodes(page)).toHaveCount(2);
    await expect(connections(page)).toHaveCount(1);
  });

  test('descartar a proposta deixa o rascunho como estava', async ({
    page,
    assistance,
    processes,
    realtime,
  }) => {
    await describeTheCase({ page, assistance, realtime });
    await deliverRound({ page, assistance, parts: ROUND_WITHOUT_QUESTION });
    await expect(applyButton(page)).toBeEnabled();
    const { id, request } = assistance.suggestions.latest();
    const before = processes.draftText(request.base.processId ?? '');

    await page.getByRole('button', { name: 'Descartar' }).click();

    await expect(describePanel(page)).toHaveCount(0);
    await expect(nodes(page)).toHaveCount(0);
    await expect
      .poll(() => assistance.suggestions.resolutions())
      .toContainEqual({ suggestionId: id, resolution: 'discarded' });
    expect(processes.draftText(request.base.processId ?? '')).toBe(before);
  });

  test('a recusa do modelo aparece, sem nada no rascunho, e deixa tentar de novo', async ({
    page,
    assistance,
    realtime,
  }) => {
    await describeTheCase({ page, assistance, realtime });

    await assistance.suggestions.fail('model_refused');

    await expect(
      describePanel(page).getByText(
        'O modelo se recusou a responder a este pedido.',
      ),
    ).toBeVisible();
    await expect(nodes(page)).toHaveCount(0);
    await page.getByRole('button', { name: 'Tentar de novo' }).click();
    await waitForRequest({ assistance, realtime, count: 2 });
  });

  test('com o limite de gasto atingido, o pedido é recusado com o motivo, sem nada no rascunho', async ({
    page,
    assistance,
  }) => {
    assistance.seedSpend(E2E_WORKSPACE.id, EXHAUSTED_SPEND);
    await startDescribedProcess(page);
    await descriptionField(page).fill(D01_TEXT);

    await page.getByRole('button', { name: 'Gerar proposta' }).click();

    await expect(describePanel(page).getByRole('alert')).toHaveText(
      'O espaço chegou ao limite de gasto do mês com a operação assistida.',
    );
    await expect(descriptionField(page)).toHaveValue(D01_TEXT);
    await expect(nodes(page)).toHaveCount(0);
    expect(assistance.suggestions.requests()).toEqual([]);
  });

  test('com o fornecedor fora do ar, mostra o motivo, sem nada no rascunho, e deixa tentar de novo', async ({
    page,
    assistance,
    realtime,
  }) => {
    await describeTheCase({ page, assistance, realtime });

    await assistance.suggestions.fail('provider_unavailable');

    await expect(describePanel(page).getByRole('alert')).toHaveText(
      'O fornecedor do modelo está fora do ar.',
    );
    await expect(nodes(page)).toHaveCount(0);
    await page.getByRole('button', { name: 'Tentar de novo' }).click();
    await waitForRequest({ assistance, realtime, count: 2 });
  });

  test('editar o rascunho depois de pedir torna a resposta obsoleta', async ({
    page,
    assistance,
    realtime,
  }) => {
    await describeTheCase({ page, assistance, realtime });
    await deliverOneByOne({
      page,
      assistance,
      parts: D01_WHOLE_PROCESS.slice(0, 2),
    });

    await page.getByRole('button', { name: 'Inserir Etapa' }).click();

    await expect(
      describePanel(page).getByText(
        'O rascunho mudou. A proposta foi descartada.',
      ),
    ).toBeVisible();
    await expect(
      page.getByRole('button', { name: 'Pedir de novo' }),
    ).toBeVisible();
    await expect(applyButton(page)).toHaveCount(0);
    await expect(nodes(page)).toHaveCount(1);
    await expect(proposal(page)).toHaveCount(0);
    await expect(
      page.getByText(D01_UNDERSTANDING, { exact: true }),
    ).toHaveCount(0);
  });
});
