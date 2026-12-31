import { expect, type Locator, type Page } from '@playwright/test';

import { openBoard } from './support/board-screen';
import { seedBinding } from './support/board-setup';
import { openCardProcess } from './support/card-process-screen';
import type { ProcessRuns } from './support/execution/process-runs';
import { PURCHASE_PROCESS, purchaseProcess } from './support/process-documents';
import {
  canvas,
  properties,
  selectNode,
} from './support/process-editor-screen';
import { publish } from './support/process-workspace-screen';
import { E2E_WORKSPACE, test } from './support/session-test';

const PROCESS_ID = 'process-purchase';
const CARD = 'Item 4';
const CARD_ID = 'item-4';
const APPROVAL = 'Aprovar a compra';
const RENAMED = 'Aprovar a despesa';
const NOTICE = 'Ajuste pedido a partir de uma explicação';
const NOT_RECORDED =
  'Os registros guardam a saída tomada, e não a avaliação da condição.';

test.use({ viewport: { width: 1600, height: 1000 } });

/** A explicação do pedido de R$ 1.000,00 numa regra "acima de": o valor registrado e a saída padrão, lado a lado. */
function explanationOf(runId: string) {
  return {
    cardId: CARD_ID,
    runId,
    processId: PROCESS_ID,
    processVersion: 1,
    generatedAt: '2026-12-31T12:00:00Z',
    statements: [
      {
        kind: 'decision',
        step: 'high',
        stepName: 'Valor alto?',
        rule: {
          mode: 'automatic',
          exits: [
            {
              id: 'alto',
              name: 'Valor alto',
              condition: 'etapas.pedido.amount > 1000',
              isDefault: false,
            },
            {
              id: 'demais',
              name: 'Demais',
              condition: null,
              isDefault: true,
            },
          ],
        },
        data: [{ step: 'request', key: 'amount', label: 'Valor', value: 1000 }],
        takenExits: ['demais'],
        references: [
          { kind: 'run', id: runId },
          { kind: 'version', id: '1' },
        ],
      },
    ],
    limitations: [
      { code: 'condition_not_recorded', text: NOT_RECORDED, step: 'high' },
    ],
    linkedRuns: [],
    unreadable: [],
    actions: [
      { kind: 'proposeAdjustment', processId: PROCESS_ID, stepId: 'approve' },
    ],
  };
}

function explainButton(page: Page): Locator {
  return page.getByRole('button', { name: 'Explicar caminho' });
}

function explanation(page: Page): Locator {
  return page.getByRole('region', { name: 'Explicação do caminho' });
}

function startRun(runs: ProcessRuns): string {
  return runs.startOnCard({ cardId: CARD_ID, bindingKey: PROCESS_ID });
}

test.describe('explicar o caminho no cartão', () => {
  test.beforeEach(({ board, processes }) => {
    processes.seed(purchaseProcess());
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: PROCESS_ID },
    });
  });

  test('mostra o registrado, o que os registros não dizem e as referências, sem pedir sugestão ao modelo', async ({
    page,
    assistance,
    runs,
  }) => {
    assistance.seedSettings(E2E_WORKSPACE.id, {
      enabled: true,
      provider: 'anthropic',
    });
    const runId = startRun(runs);
    assistance.seedExplanation(CARD_ID, explanationOf(runId));
    await openBoard(page);
    await openCardProcess({ page, cardTitle: CARD });
    expect(assistance.explanationRequests).toEqual([]);

    await explainButton(page).click();

    const path = explanation(page).getByRole('list', {
      name: 'Caminho registrado',
    });
    await expect(path).toContainText('Decisão: Valor alto?');
    await expect(
      path.getByRole('group', { name: 'Valor registrado' }),
    ).toContainText('Valor: 1.000');
    await expect(
      path.getByRole('group', { name: 'Regra da versão 1' }),
    ).toContainText('etapas.pedido.amount > 1000');
    await expect(
      path.getByRole('group', { name: 'Saída tomada' }),
    ).toContainText('Demais');
    await expect(
      path.getByRole('group', { name: 'Referências' }),
    ).toContainText(`Execução ${runId}`);
    await expect(
      explanation(page).getByRole('list', {
        name: 'O que os registros não dizem',
      }),
    ).toHaveText(NOT_RECORDED);
    expect(assistance.explanationRequests).toEqual([
      { cardId: CARD_ID, runId: null },
    ]);
    expect(assistance.suggestions.requests()).toEqual([]);
  });

  test('o ajuste abre o rascunho na etapa, e o cartão em curso segue na versão dele depois de publicar', async ({
    page,
    assistance,
    processes,
    runs,
  }) => {
    test.slow();
    assistance.seedSettings(E2E_WORKSPACE.id, {
      enabled: true,
      provider: 'anthropic',
    });
    const runId = startRun(runs);
    assistance.seedExplanation(CARD_ID, explanationOf(runId));
    await openBoard(page);
    await openCardProcess({ page, cardTitle: CARD });
    await explainButton(page).click();

    await explanation(page)
      .getByRole('link', { name: 'Propor ajuste no processo' })
      .click();

    await expect(page.getByRole('note', { name: NOTICE })).toContainText(
      `Etapa ${APPROVAL}, explicada da versão 1.`,
    );
    await expect(canvas(page).getByText(APPROVAL)).toBeVisible();
    expect(assistance.suggestions.requests()).toEqual([]);

    await selectNode(page, APPROVAL);
    await properties(page).getByLabel('Título', { exact: true }).fill(RENAMED);
    await expect(canvas(page).getByText(RENAMED)).toBeVisible();
    await publish(page, 2);
    await expect
      .poll(() => processes.versionNumbers(PROCESS_ID))
      .toEqual([1, 2]);

    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await expect(section).toContainText(`${PURCHASE_PROCESS}, versão 1`);
    expect(
      runs.world.runs.map((run) => [run.cardId, run.processVersion]),
    ).toContainEqual([CARD_ID, 1]);
  });

  test('com a chave desligada, o cartão segue sem o botão', async ({
    page,
    assistance,
    runs,
  }) => {
    startRun(runs);
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await expect(section).toContainText(`${PURCHASE_PROCESS}, versão 1`);
    await expect.poll(() => assistance.reads).toContain(E2E_WORKSPACE.id);

    await expect(explainButton(page)).toHaveCount(0);
    expect(assistance.explanationRequests).toEqual([]);
  });

  test('desligada com o cartão aberto, a explicação não vem e o cartão segue', async ({
    page,
    assistance,
    runs,
  }) => {
    assistance.seedSettings(E2E_WORKSPACE.id, {
      enabled: true,
      provider: 'anthropic',
    });
    assistance.seedExplanation(CARD_ID, explanationOf(startRun(runs)));
    await openBoard(page);
    await openCardProcess({ page, cardTitle: CARD });
    await expect(explainButton(page)).toBeVisible();

    assistance.changeElsewhere(E2E_WORKSPACE.id, {
      enabled: false,
      provider: 'anthropic',
    });
    await explainButton(page).click();

    await expect(
      page.getByRole('alert').filter({
        hasText: 'A operação assistida foi desligada neste espaço.',
      }),
    ).toBeVisible();
    await expect(explanation(page)).toHaveCount(0);
  });

  test('cartão sem execução: diz que ainda não há registros dela', async ({
    page,
    assistance,
  }) => {
    assistance.seedSettings(E2E_WORKSPACE.id, {
      enabled: true,
      provider: 'anthropic',
    });
    assistance.seedExplanation(CARD_ID, {
      cardId: CARD_ID,
      generatedAt: '2026-12-31T12:00:00Z',
      statements: [
        {
          kind: 'card',
          card: { columnId: 'doing' },
          references: [{ kind: 'card', id: CARD_ID }],
        },
      ],
      limitations: [],
      linkedRuns: [],
      unreadable: [],
      actions: [],
    });
    await openBoard(page);
    await openCardProcess({ page, cardTitle: CARD });

    await explainButton(page).click();

    await expect(explanation(page)).toContainText(
      'Este cartão ainda não tem execução.',
    );
  });

  test('com a explicação indisponível, diz o motivo e oferece tentar de novo', async ({
    page,
    assistance,
    runs,
  }) => {
    assistance.seedSettings(E2E_WORKSPACE.id, {
      enabled: true,
      provider: 'anthropic',
    });
    startRun(runs);
    assistance.loseExplanation(CARD_ID);
    await openBoard(page);
    await openCardProcess({ page, cardTitle: CARD });

    await explainButton(page).click();

    const refusal = page
      .getByRole('alert')
      .filter({ hasText: 'A explicação do caminho está indisponível agora.' });
    await expect(refusal).toBeVisible();
    await expect(
      refusal.getByRole('button', { name: 'Tentar de novo' }),
    ).toBeVisible();
    await expect(explanation(page)).toHaveCount(0);
  });

  test('com o serviço em erro, diz que não explicou e a nova tentativa traz o caminho', async ({
    page,
    assistance,
    runs,
    mockScenario,
  }) => {
    assistance.seedSettings(E2E_WORKSPACE.id, {
      enabled: true,
      provider: 'anthropic',
    });
    const runId = startRun(runs);
    assistance.seedExplanation(CARD_ID, explanationOf(runId));
    await openBoard(page);
    await openCardProcess({ page, cardTitle: CARD });
    await expect(explainButton(page)).toBeVisible();
    await mockScenario.start('error');

    await explainButton(page).click();

    const refusal = page
      .getByRole('alert')
      .filter({ hasText: 'Não foi possível explicar o caminho.' });
    await expect(refusal).toBeVisible();
    await expect(explanation(page)).toHaveCount(0);

    await mockScenario.stop();
    await refusal.getByRole('button', { name: 'Tentar de novo' }).click();

    await expect(
      explanation(page).getByRole('list', { name: 'Caminho registrado' }),
    ).toContainText('Decisão: Valor alto?');
  });
});
