import { expect } from '@playwright/test';

import { seedBinding } from './support/board-setup';
import { boxOf } from './support/box';
import { flowPosition } from './support/flow-geometry';
import {
  expectThinEvenBorder,
  strayLines,
  styleOf,
} from './support/process-diagram-lines';
import {
  canvas,
  draftStatus,
  edge,
  port,
  toolbar,
} from './support/process-editor-screen';
import {
  activityOf,
  chooseTheme,
  circleOf,
  diamondOf,
  expectBpmnShapes,
  nodeIn,
  openShapesEditor,
  PANEL_THEMES,
  partStyleOf,
  shapeOf,
  textOf,
} from './support/process-element-shapes';
import { singleStepSimulation } from './support/process-service/simulation-answers';
import {
  ACTIVITY_IDS,
  APPROVAL_ID,
  AUTOMATED_ID,
  CALLED_ID,
  DECISION,
  DECISION_ID,
  EMBEDDED_ID,
  everyFigureWithError,
  FOR_EACH_ID,
  flowKindsOfCatalog,
  GATEWAY_IDS,
  GATEWAY_SIGNS,
  HUMAN_ID,
  HUMAN_STEP,
  INTERRUPTING_ID,
  NON_INTERRUPTING_ID,
  RECEIVE_ID,
  SCRIPT_ID,
  SHAPE_NODES,
  SHAPES_PROCESS_ID,
  STEP_ID,
  shapesProcess,
  THROW_ID,
  TIMER_ID,
  WAIT_ID,
} from './support/process-shapes-sample';
import { SAVED_ON_SERVER } from './support/process-workspace-screen';
import { expectCurrentStep, runDiagram } from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1920, height: 1200 } });

const CARD_ID = 'item-4';
const YES_FLOW = `Conexão de ${DECISION} para Reunir as cotações, Sim`;
/** Folga, em pixels da tela, para a medida arredondada de duas caixas. */
const ROUNDING = 1.5;
/** Um canto da caixa do bloco, longe da forma, que fica no centro dela. */
const CORNER = 4;

test.describe('processos: forma dos elementos', () => {
  test('a amostra tem um bloco de cada tipo do catálogo', () => {
    const kinds = new Set(SHAPE_NODES.map((node) => node.type));

    expect(kinds).toEqual(new Set(flowKindsOfCatalog()));
  });

  for (const theme of PANEL_THEMES) {
    test(`no editor, no tema ${theme.label.toLowerCase()}, todo tipo tem a figura do BPMN, sem traço reservado`, async ({
      page,
      processes,
    }) => {
      await openShapesEditor({ page, processes });
      await chooseTheme(page, theme);

      await expectBpmnShapes(canvas(page));
      expect(await strayLines(canvas(page))).toEqual([]);
    });

    test(`no diagrama da execução, no tema ${theme.label.toLowerCase()}, todo tipo tem a mesma figura do editor`, async ({
      page,
      board,
      processes,
      runs,
    }) => {
      processes.seed(shapesProcess());
      seedBinding({
        board,
        binding: { triggerColumnId: 'done', processId: SHAPES_PROCESS_ID },
      });
      runs.script({ processId: SHAPES_PROCESS_ID, stops: [[HUMAN_ID]] });
      const runId = runs.startOnCard({
        cardId: CARD_ID,
        bindingKey: SHAPES_PROCESS_ID,
      });
      await page.goto(`/processos/execucao?run=${runId}`);
      await expectCurrentStep({ page, step: HUMAN_STEP });
      await chooseTheme(page, theme);

      await expectBpmnShapes(runDiagram(page));
      expect(await strayLines(runDiagram(page))).toEqual([]);
    });
  }

  test('na simulação, todo tipo tem a mesma figura do editor', async ({
    page,
    processes,
  }) => {
    processes.answerSimulation(
      singleStepSimulation({ step: HUMAN_ID, name: HUMAN_STEP }),
    );
    await openShapesEditor({ page, processes });

    await toolbar(page).getByRole('button', { name: 'Simular' }).click();

    const diagram = runDiagram(page);
    await expect(nodeIn(diagram, DECISION_ID)).toBeVisible();
    await expectBpmnShapes(diagram);
  });

  test('o Início, o intermediário e o Fim são círculos abertos, de linha fina, dupla fina e grossa', async ({
    page,
    processes,
  }) => {
    await openShapesEditor({ page, processes });
    const secondLineOf = (id: string, property: string) =>
      partStyleOf({
        element: circleOf(nodeIn(canvas(page), id)),
        part: '::before',
        property,
      });

    await expectThinEvenBorder(circleOf(nodeIn(canvas(page), 'start')));
    expect(await secondLineOf('start', 'content')).toBe('none');
    for (const id of [WAIT_ID, THROW_ID, TIMER_ID]) {
      await expectThinEvenBorder(circleOf(nodeIn(canvas(page), id)));
      expect(await secondLineOf(id, 'border-top-style')).toBe('solid');
      expect(await secondLineOf(id, 'border-top-width')).toBe('1px');
    }
    const end = circleOf(nodeIn(canvas(page), 'end'));
    await expect(end).toHaveCSS('border-top-width', '3px');
    await expect(end).toHaveCSS('border-top-style', 'solid');
    expect(await secondLineOf('end', 'content')).toBe('none');

    const background = await styleOf(canvas(page), 'background-color');
    for (const id of ['start', TIMER_ID, 'end']) {
      const circle = circleOf(nodeIn(canvas(page), id));
      await expect(circle).toHaveCSS('background-color', background);
    }
    for (const id of ['start', 'end']) {
      await expect(
        nodeIn(canvas(page), id).locator('.process-marker'),
      ).toHaveCount(0);
    }
  });

  test('a borda do evento preso é contínua quando interrompe e tracejada quando não', async ({
    page,
    processes,
  }) => {
    await openShapesEditor({ page, processes });

    for (const [id, line] of [
      [INTERRUPTING_ID, 'solid'],
      [NON_INTERRUPTING_ID, 'dashed'],
    ] as const) {
      const circle = circleOf(nodeIn(canvas(page), id));
      await expect(circle).toHaveCSS('border-top-style', line);
      expect(
        await partStyleOf({
          element: circle,
          part: '::before',
          property: 'border-top-style',
        }),
      ).toBe(line);
    }
  });

  test('o desvio é um losango de linha fina, com o sinal dele no meio, e a ligação que sai dele começa lisa', async ({
    page,
    processes,
  }) => {
    await openShapesEditor({ page, processes });

    for (const [id, sign] of Object.entries(GATEWAY_SIGNS)) {
      const node = nodeIn(canvas(page), id);
      const marker = node.locator('.process-marker');
      await expectThinEvenBorder(diamondOf(node));
      await expect(marker).toHaveText(sign);

      const shape = await boxOf(shapeOf(node));
      const diamond = await boxOf(diamondOf(node));
      const inside = await boxOf(marker);
      expect(Math.abs(diamond.width - shape.width)).toBeLessThan(ROUNDING);
      expect(Math.abs(diamond.height - shape.height)).toBeLessThan(ROUNDING);
      expect(
        Math.abs(inside.x + inside.width / 2 - shape.x - shape.width / 2),
      ).toBeLessThan(ROUNDING);
      expect(
        Math.abs(inside.y + inside.height / 2 - shape.y - shape.height / 2),
      ).toBeLessThan(ROUNDING);
    }
    const flow = edge(page, YES_FLOW);
    await expect(flow).toHaveCount(1);
    await expect(flow.locator('.process-flow-mark')).toHaveCount(0);
    await expect(flow.locator('path').first()).not.toHaveAttribute(
      'marker-start',
      /.+/,
    );
  });

  test('a atividade mostra o tipo no canto de cima e os marcadores no centro da base, e só a chamada tem a borda grossa', async ({
    page,
    processes,
  }) => {
    await openShapesEditor({ page, processes });
    const activity = (id: string) => activityOf(nodeIn(canvas(page), id));

    await expect(activity(STEP_ID).locator('.process-marker')).toHaveCount(0);
    for (const [id, marker] of [
      [HUMAN_ID, 'user'],
      [AUTOMATED_ID, 'service'],
      [SCRIPT_ID, 'script'],
      [RECEIVE_ID, 'receive'],
    ] as const) {
      const block = await boxOf(activity(id));
      const corner = activity(id).locator('.process-activity__type');
      const type = await boxOf(corner.locator(`.process-marker--${marker}`));
      expect(type.x + type.width).toBeLessThan(block.x + block.width / 4);
      expect(type.y + type.height).toBeLessThan(block.y + block.height / 2);
    }
    for (const [id, marker, sign] of [
      [EMBEDDED_ID, 'collapsed', '+'],
      [CALLED_ID, 'collapsed', '+'],
      [FOR_EACH_ID, 'multi-instance', '|||'],
    ] as const) {
      const block = await boxOf(activity(id));
      const drawn = activity(id).locator('.process-marker');
      await expect(drawn).toHaveCount(1);
      await expect(drawn).toHaveClass(new RegExp(`--${marker}$`));
      await expect(drawn).toHaveText(sign);
      const base = await boxOf(drawn);
      expect(
        Math.abs(base.x + base.width / 2 - block.x - block.width / 2),
      ).toBeLessThan(ROUNDING);
      expect(base.y).toBeGreaterThan(block.y + block.height / 2);
      expect(base.y + base.height).toBeLessThan(block.y + block.height);
    }
    const plus = activity(EMBEDDED_ID).locator('.process-marker--collapsed');
    await expectThinEvenBorder(plus);
    for (const id of ACTIVITY_IDS) {
      const width = id === CALLED_ID ? '3px' : '1px';
      for (const side of ['top', 'right', 'bottom', 'left']) {
        await expect(activity(id)).toHaveCSS(`border-${side}-width`, width);
        await expect(activity(id)).toHaveCSS(`border-${side}-style`, 'solid');
      }
    }
  });
});

test.describe('processos: nome, saídas e realces na forma', () => {
  test('o nome do evento e do desvio fica ao lado da forma, e o da atividade, dentro', async ({
    page,
    processes,
  }) => {
    await openShapesEditor({ page, processes });

    for (const id of ['start', WAIT_ID, THROW_ID, 'end', ...GATEWAY_IDS]) {
      const node = nodeIn(canvas(page), id);
      const name = await boxOf(textOf(node));
      const shape = await boxOf(shapeOf(node));
      expect(name.x).toBeGreaterThanOrEqual(shape.x + shape.width);
      expect(name.y).toBeLessThan(shape.y + shape.height);
      expect(name.y + name.height).toBeGreaterThan(shape.y);
    }
    for (const id of ACTIVITY_IDS) {
      const node = nodeIn(canvas(page), id);
      const name = await boxOf(textOf(node));
      const block = await boxOf(activityOf(node));
      expect(name.x).toBeGreaterThan(block.x);
      expect(name.y).toBeGreaterThan(block.y);
      expect(name.x + name.width).toBeLessThan(block.x + block.width);
      expect(name.y + name.height).toBeLessThan(block.y + block.height);
    }
  });

  test('as saídas partem da borda da forma, e o nome fica ao lado do ponto só enquanto ele está solto', async ({
    page,
    processes,
  }) => {
    await openShapesEditor({ page, processes });
    const looseNames = (id: string) =>
      nodeIn(canvas(page), id).locator('.process-port-name');

    await expect(looseNames(DECISION_ID)).toHaveText(['Não']);
    await expect(
      canvas(page).locator('.process-edge-label').filter({ hasText: 'Sim' }),
    ).toHaveCount(1);
    await expect(looseNames(WAIT_ID)).toHaveText([
      'Evento recebido',
      'Prazo expirado',
    ]);
    await expect(looseNames(APPROVAL_ID)).toHaveText(['Aprovado', 'Rejeitado']);

    const shape = await boxOf(shapeOf(nodeIn(canvas(page), DECISION_ID)));
    const branch = await boxOf(port(page, `Ramo Não de ${DECISION}`));
    const wanted = {
      x: shape.x + shape.width * 0.75,
      y: shape.y + shape.height * 0.75,
    };
    expect(Math.abs(branch.x + branch.width / 2 - wanted.x)).toBeLessThan(
      ROUNDING,
    );
    expect(Math.abs(branch.y + branch.height / 2 - wanted.y)).toBeLessThan(
      ROUNDING,
    );
  });

  test('o vazio em volta da forma deixa o clique passar, e o nome seleciona o bloco', async ({
    page,
    processes,
  }) => {
    await openShapesEditor({ page, processes });
    await toolbar(page).getByRole('button', { name: 'Ajustar à tela' }).click();
    const start = nodeIn(canvas(page), 'start');

    await textOf(start).click();
    await expect(start).toHaveClass(/\bselected\b/);
    await expect(circleOf(start)).not.toHaveCSS('box-shadow', 'none');

    const { x, y } = await boxOf(start);
    await page.mouse.click(x + CORNER, y + CORNER);
    await expect(start).not.toHaveClass(/\bselected\b/);
    await expect(circleOf(start)).toHaveCSS('box-shadow', 'none');
  });

  test('o contorno e o ícone do problema acompanham a figura', async ({
    page,
    processes,
  }) => {
    processes.answerValidation(everyFigureWithError);
    await openShapesEditor({ page, processes });
    const nodeOf = (id: string) => nodeIn(canvas(page), id);

    for (const outlined of [
      diamondOf(nodeOf(DECISION_ID)),
      circleOf(nodeOf('end')),
      activityOf(nodeOf(STEP_ID)),
    ]) {
      await expect(outlined).toHaveCSS('outline-style', 'solid');
      await expect(outlined).toHaveCSS('outline-offset', '2px');
    }
    for (const id of [DECISION_ID, 'end', STEP_ID]) {
      const marker = nodeOf(id).locator('.process-block__issue');
      await expect(marker.locator('svg')).toBeVisible();
      await expect(marker).toContainText('Problemas: ');
    }
    await expect(nodeOf(DECISION_ID).locator('.process-element')).toHaveCSS(
      'outline-style',
      'none',
    );
  });

  test('o desenho já gravado abre no mesmo lugar e sem alteração a salvar', async ({
    page,
    processes,
  }) => {
    await openShapesEditor({ page, processes });
    await expect(draftStatus(page)).toHaveText(SAVED_ON_SERVER);

    for (const { id, position, parentId } of SHAPE_NODES) {
      if (parentId === undefined) {
        const drawn = await flowPosition(nodeIn(canvas(page), id));
        expect(drawn).toEqual(position);
      }
    }
    await toolbar(page).getByRole('button', { name: 'Ajustar à tela' }).click();
    await expect(draftStatus(page)).toHaveText(SAVED_ON_SERVER);
  });
});
