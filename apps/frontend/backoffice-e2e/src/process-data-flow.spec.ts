import { expect, type Locator, type Page } from '@playwright/test';

import { openBoard } from './support/board-screen';
import {
  activeStep,
  startProcess,
  trailSummary,
} from './support/card-process-screen';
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
  /** Valor do pedido, como a pessoa digita. */
  readonly amount: string;
}

/** Inicia o processo no card "Item 1" e conclui o pedido com o valor dado; devolve a seção "Processo". */
async function placeOrder({ page, amount }: OrderParams): Promise<Locator> {
  await openBoard(page);
  const section = await startProcess({
    page,
    cardTitle: 'Item 1',
    processName: PROCESS_NAME,
  });
  const order = activeStep(section, 'Pedido');
  await order.getByLabel('Valor', { exact: true }).fill(amount);
  await order.getByRole('button', { name: 'Concluir etapa' }).click();
  return section;
}

test.describe('Dados entre etapas', () => {
  test('a decisão segue sozinha pela condição montada no construtor', async ({
    page,
    processes,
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

    const section = await placeOrder({ page, amount: '1500' });

    await expect(activeStep(section, 'Aprovar na diretoria')).toBeVisible();
    await expect(activeStep(section, 'Valor alto?')).toHaveCount(0);
    await trailSummary(section).click();
    await expect(
      section.getByText(
        'Etapa Valor alto?, caminho escolhido: Alto (pela regra).',
      ),
    ).toBeVisible();
  });

  test('pelo caminho padrão, a etapa seguinte abre com o valor calculado e o card lista os dados', async ({
    page,
    processes,
  }) => {
    seedOrderProcess({ processes, condition: RULE });
    await openOrderEditor(page);
    await publish(page, 1);

    const section = await placeOrder({ page, amount: '500' });

    const buy = activeStep(section, 'Comprar');
    await expect(buy.getByLabel('Total', { exact: true })).toHaveValue('1000');

    await section
      .getByRole('button', { name: 'Dados do processo (2 etapas)' })
      .click();
    const data = section.getByRole('list', { name: 'Dados do processo' });
    await expect(data.getByText('Caminho seguido')).toBeVisible();
    await expect(data.getByText('Baixo', { exact: true })).toBeVisible();
    await expect(data.getByText('500', { exact: true })).toBeVisible();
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
