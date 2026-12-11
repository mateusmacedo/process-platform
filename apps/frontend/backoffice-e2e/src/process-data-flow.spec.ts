import { expect, type Locator, type Page } from '@playwright/test';

import { openBoard } from './support/board-screen';
import type { BoardWorld } from './support/board-service/world';
import { seedBinding } from './support/board-setup';
import {
  openCardProcess,
  openStepDecision,
  runStep,
  startLinkedProcess,
} from './support/card-process-screen';
import type { ProcessRuns } from './support/execution/process-runs';
import type { ScriptStep } from './support/execution/run-scripts';
import {
  connect,
  type DraftNode,
  endNode,
  processWithDraft,
  startNode,
} from './support/process-drafts';
import {
  openEditor,
  properties,
  selectNode,
} from './support/process-editor-screen';
import { refusedCondition } from './support/process-service/validation-answers';
import type { ProcessWorld } from './support/process-service/world';
import { publish } from './support/process-workspace-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const PROCESS_ID = 'process-data';
const PROCESS_NAME = 'Pedido com regra';
const EDITOR_ADDRESS = `/processos?processo=${PROCESS_ID}`;
const RULE = 'etapas.pedido.valor > 1000';
const UNKNOWN_DATA_CONDITION = 'etapas.pedido.total > 1000';

/** O texto que o serviço dá ao ramo cuja condição lê um dado que o bloco não tem. */
const UNKNOWN_DATA_PROBLEM =
  'Valor alto?: a condição do ramo Alto: o bloco Pedido não tem o dado "total".';

interface DecisionParams {
  /** A decisão já segue sozinha, com a condição escrita no ramo "Alto". */
  readonly condition?: string;
}

/**
 * Pedido (campo Valor) > Valor alto? > Alto: Aprovar na diretoria; Baixo (padrão): Comprar, com o campo Total
 * calculado a partir do valor do pedido.
 */
function orderNodes({ condition }: DecisionParams): readonly DraftNode[] {
  const automatic = condition === undefined ? {} : { automatic: true };
  return [
    startNode({ x: 40, y: 0 }),
    {
      id: 'order',
      type: 'human-task',
      position: { x: 0, y: 120 },
      data: {
        label: 'Pedido',
        role: 'Solicitante',
        fields: [
          { id: 'f-valor', label: 'Valor', type: 'number', required: true },
        ],
      },
    },
    {
      id: 'range',
      type: 'decision',
      position: { x: 20, y: 300 },
      data: {
        label: 'Valor alto?',
        ...automatic,
        branches: [
          { id: 'alto', label: 'Alto', ...(condition ? { condition } : {}) },
          { id: 'baixo', label: 'Baixo' },
        ],
        defaultBranchId: 'baixo',
      },
    },
    {
      id: 'board',
      type: 'human-task',
      position: { x: -220, y: 480 },
      data: { label: 'Aprovar na diretoria', role: 'Diretoria' },
    },
    {
      id: 'buy',
      type: 'task',
      position: { x: 220, y: 480 },
      data: {
        label: 'Comprar',
        fields: [
          {
            id: 'f-total',
            label: 'Total',
            type: 'number',
            required: false,
            initial: 'etapas.pedido.valor * 2',
          },
        ],
      },
    },
    endNode({ x: -180, y: 660 }),
    {
      id: 'end-buy',
      type: 'end',
      position: { x: 260, y: 660 },
      data: { label: 'Comprado', outcome: 'completed' },
    },
  ];
}

interface SeedParams extends DecisionParams {
  readonly processes: ProcessWorld;
}

function seedOrderProcess({ processes, condition }: SeedParams) {
  processes.seed(
    processWithDraft({
      id: PROCESS_ID,
      name: PROCESS_NAME,
      draft: {
        nodes: orderNodes({ condition }),
        edges: [
          connect({ source: 'start', target: 'order' }),
          connect({ source: 'order', target: 'range' }),
          connect({ source: 'range', target: 'board', sourceHandle: 'alto' }),
          connect({ source: 'range', target: 'buy', sourceHandle: 'baixo' }),
          connect({ source: 'board', target: 'end' }),
          connect({ source: 'buy', target: 'end-buy' }),
        ],
      },
    }),
  );
}

async function openOrderEditor(page: Page) {
  await openEditor(page, {
    address: EDITOR_ADDRESS,
    block: 'Aprovar na diretoria',
  });
}

interface OrderParams {
  readonly page: Page;
  readonly board: BoardWorld;
  readonly runs: ProcessRuns;
  /** Valor do pedido, como a pessoa digita. */
  readonly amount: string;
  /**
   * A etapa em que o `run` para depois do pedido: o caminho que a condição escolhe no serviço e, quando o teste diz, os
   * valores iniciais que o interpretador calcularia e o que a decisão automática deixou.
   */
  readonly next: string | ScriptStep;
}

/**
 * Vincula a versão publicada ao quadro, inicia o processo no card "Item 1" e decide o pedido com o valor dado;
 * devolve a seção "Processo".
 *
 * WHY: só o `run` avalia a condição (CEL); o `run` simulado não a avalia e segue pelo caminho que o teste diz.
 */
async function placeOrder(params: OrderParams): Promise<Locator> {
  const { page, board, runs, amount, next } = params;
  seedBinding({
    board,
    binding: { triggerColumnId: 'done', processId: PROCESS_ID },
  });
  runs.script({ processId: PROCESS_ID, stops: [['order'], [next]] });
  await openBoard(page);
  const section = await openCardProcess({ page, cardTitle: 'Item 1' });
  await startLinkedProcess({ section, binding: `${PROCESS_NAME}, versão 1` });
  const order = await openStepDecision({ page, section, stepName: 'Pedido' });
  await order.getByLabel('Valor', { exact: true }).fill(amount);
  await order.getByRole('button', { name: 'Concluir etapa' }).click();
  await expect(order).toBeHidden();
  return section;
}

interface DecidedValuesParams {
  readonly runs: ProcessRuns;
  readonly stepName: string;
}

/** Os valores que a decisão da etapa levou ao `task`. */
function decidedValues({ runs, stepName }: DecidedValuesParams): unknown {
  const task = runs.world.tasks.find(
    (candidate) => candidate.stepName === stepName,
  );
  return task?.decision?.values;
}

test.describe('Dados entre etapas', () => {
  test('a condição montada no construtor é publicada, e o valor do pedido vai ao serviço que decide o caminho', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    seedOrderProcess({ processes });
    await openOrderEditor(page);
    await selectNode(page, 'Valor alto?');
    const panel = properties(page);

    await panel
      .getByRole('checkbox', { name: 'Decidir sozinho pelas condições' })
      .check();
    await panel
      .getByLabel('Dado da condição do ramo Alto')
      .selectOption({ label: 'Pedido: Valor' });
    await panel
      .getByLabel('Comparação da condição do ramo Alto')
      .selectOption({ label: 'é maior que' });
    await panel.getByLabel('Valor da condição do ramo Alto').fill('1000');

    await expect(
      panel.getByLabel('Condição do ramo Alto', { exact: true }),
    ).toHaveValue(RULE);
    await publish(page, 1);

    const section = await placeOrder({
      page,
      board,
      runs,
      amount: '1500',
      next: 'board',
    });

    await expect(
      runStep({ section, name: 'Aprovar na diretoria' }),
    ).toBeVisible();
    await expect(runStep({ section, name: 'Valor alto?' })).toHaveCount(0);
    expect(decidedValues({ runs, stepName: 'Pedido' })).toEqual({
      'f-valor': 1500,
    });
    const published = processes.find(PROCESS_ID)?.versions[0]?.document;
    expect(JSON.stringify(published)).toContain(RULE);
  });

  test('pelo caminho padrão, a etapa seguinte abre com o valor calculado e o card lista os dados', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    seedOrderProcess({ processes, condition: RULE });
    await openOrderEditor(page);
    await publish(page, 1);

    const section = await placeOrder({
      page,
      board,
      runs,
      amount: '500',
      next: {
        step: 'buy',
        initialValues: { 'f-total': '1000' },
        passedThrough: { range: { exit: 'Baixo' } },
      },
    });

    await section
      .getByRole('button', { name: 'Dados do processo (2 etapas)' })
      .click();
    const data = section.getByRole('list', { name: 'Dados do processo' });
    await expect(data.getByText('Valor', { exact: true })).toBeVisible();
    await expect(data.getByText('500', { exact: true })).toBeVisible();
    await expect(data.getByText('Caminho seguido')).toBeVisible();
    await expect(data.getByText('Baixo', { exact: true })).toBeVisible();
    const buy = await openStepDecision({ page, section, stepName: 'Comprar' });
    await expect(buy.getByLabel('Total', { exact: true })).toHaveValue('1000');
    await buy.getByRole('button', { name: 'Concluir etapa' }).click();
    await expect(buy).toBeHidden();
    expect(decidedValues({ runs, stepName: 'Comprar' })).toEqual({
      'f-total': 1000,
    });
    await expect(section).toContainText('O processo terminou: Concluído.');
  });

  test('o editor aponta a condição que lê um dado que não existe e lista os dados disponíveis', async ({
    page,
    processes,
  }) => {
    seedOrderProcess({ processes, condition: UNKNOWN_DATA_CONDITION });
    processes.answerValidation(
      refusedCondition({
        nodeId: 'range',
        branchId: 'alto',
        condition: UNKNOWN_DATA_CONDITION,
        message: UNKNOWN_DATA_PROBLEM,
      }),
    );
    await openOrderEditor(page);
    await selectNode(page, 'Valor alto?');
    const panel = properties(page);
    const condition = panel.getByLabel('Condição do ramo Alto', {
      exact: true,
    });

    await expect(condition).toHaveAttribute('aria-invalid', 'true');
    await expect(panel.getByText(UNKNOWN_DATA_PROBLEM).first()).toBeVisible();
    await expect(
      page.getByRole('button', { name: 'Publicar versão' }),
    ).toBeDisabled();

    await panel.getByText('Dados disponíveis').click();
    await expect(panel.getByText('etapas.pedido.valor')).toBeVisible();

    await condition.fill(RULE);

    await expect(condition).not.toHaveAttribute('aria-invalid', 'true');
    await expect(panel.getByText(UNKNOWN_DATA_PROBLEM)).toHaveCount(0);
    await expect(
      page.getByRole('button', { name: 'Publicar versão' }),
    ).toBeEnabled();
  });
});
