import { expect, type Page } from '@playwright/test';

import { seedBinding } from './support/board-setup';
import { boxOf } from './support/box';
import {
  blockOf,
  contrastOf,
  dataLinesOf,
  expectDottedDataLine,
  expectOpenRectangle,
  expectSolidFlow,
  expectThinEvenBorder,
  lineOf,
  noteOf,
  ringContrastOf,
  strayLines,
  styleOf,
} from './support/process-diagram-lines';
import {
  canvas,
  edge,
  openEditor,
  port,
  properties,
  toolbar,
} from './support/process-editor-screen';
import { circleOf, diamondOf, nodeIn } from './support/process-element-shapes';
import {
  CALLED_ID,
  CHECK_ID,
  CHECK_STEP,
  EMBEDDED_ID,
  everyMarkSimulation,
  FLOW_PROBLEM,
  JOIN_IDS,
  LINES_PROCESS_ID,
  linesProcess,
  NON_INTERRUPTING_ID,
  NOTE,
  problemsOfEveryKind,
  RAISED_ID,
  REFUSED_FLOW_ID,
  SPLIT,
  SPLIT_ID,
  WAITING_JOIN_ID,
} from './support/process-lines-sample';
import type { ProcessWorld } from './support/process-service/world';
import {
  expectCurrentStep,
  openCurrentStep,
  runDiagram,
} from './support/run-diagram-screen';
import { test } from './support/session-test';
import { openThemeMenu } from './theme-menu';

test.use({ viewport: { width: 1600, height: 1000 } });

const EDITOR_ADDRESS = `/processos?processo=${LINES_PROCESS_ID}`;
const CARD_ID = 'item-4';
const PROBLEM_TAG = `Problema: ${FLOW_PROBLEM}`;
/** O contraste mínimo do WCAG 2 (AA) para texto pequeno. */
const MIN_TEXT_CONTRAST = 4.5;
/** O contraste mínimo do WCAG 2 (AA) para a linha que mostra o estado de um componente. */
const MIN_STATE_CONTRAST = 3;
/** Movimentos do mouse até o ponto de chegada, para o React Flow registrar a ligação em andamento. */
const DRAG_STEPS = 10;

interface PanelTheme {
  /** O nome da opção no menu do cabeçalho. */
  readonly label: string;
  /** O valor de `data-coreui-theme` com ela escolhida. */
  readonly name: string;
}

const LIGHT: PanelTheme = { label: 'Claro', name: 'light' };
const DARK: PanelTheme = { label: 'Escuro', name: 'dark' };

async function chooseTheme(page: Page, theme: PanelTheme) {
  await openThemeMenu(page);
  await page.getByRole('button', { name: theme.label, exact: true }).click();
  await expect(page.locator('html')).toHaveAttribute(
    'data-coreui-theme',
    theme.name,
  );
}

interface EditorParams {
  readonly page: Page;
  readonly processes: ProcessWorld;
}

async function openLinesEditor({ page, processes }: EditorParams) {
  processes.seed(linesProcess());
  await openEditor(page, { address: EDITOR_ADDRESS, block: CHECK_STEP });
}

/** Abre o editor com um problema numa ligação, um erro num bloco e um aviso noutro, já na tela. */
async function openEditorWithProblems({ page, processes }: EditorParams) {
  processes.answerValidation(problemsOfEveryKind);
  await openLinesEditor({ page, processes });
  await expect(canvas(page).getByText(PROBLEM_TAG)).toBeVisible();
}

/** Abre a simulação parada com as quatro marcas do diagrama da execução. */
async function openSimulation(page: Page) {
  await toolbar(page).getByRole('button', { name: 'Simular' }).click();
  await expect(blockOf(runDiagram(page), WAITING_JOIN_ID)).toBeVisible();
}

test.describe('processos: linhas do editor', () => {
  test('só o evento que não interrompe tem linha tracejada, mesmo com problemas no desenho', async ({
    page,
    processes,
  }) => {
    await openEditorWithProblems({ page, processes });

    expect(await strayLines(canvas(page))).toEqual([]);
    await expect(circleOf(nodeIn(canvas(page), NON_INTERRUPTING_ID))).toHaveCSS(
      'border-top-style',
      'dashed',
    );
  });

  test('a tarefa, o subprocesso, a decisão e as reuniões têm uma linha fina, igual nos quatro lados', async ({
    page,
    processes,
  }) => {
    await openLinesEditor({ page, processes });

    for (const id of [CHECK_ID, EMBEDDED_ID]) {
      await expectThinEvenBorder(blockOf(canvas(page), id));
    }
    for (const id of [SPLIT_ID, ...JOIN_IDS]) {
      await expectThinEvenBorder(diamondOf(nodeIn(canvas(page), id)));
    }
  });

  test('a linha grossa só aparece na atividade de chamada', async ({
    page,
    processes,
  }) => {
    await openLinesEditor({ page, processes });

    const activity = (id: string) => blockOf(canvas(page), id);

    await expect(activity(CALLED_ID)).toHaveCSS('border-top-width', '3px');
    await expect(activity(EMBEDDED_ID)).toHaveCSS('border-top-width', '1px');
    await expect(activity(CHECK_ID)).toHaveCSS('border-top-width', '1px');
  });

  test('a ligação com problema é contínua, mais grossa, com seta cheia e a etiqueta do problema', async ({
    page,
    processes,
  }) => {
    await openEditorWithProblems({ page, processes });

    await expectSolidFlow(lineOf(canvas(page), REFUSED_FLOW_ID));
    await expect(
      edge(page, `Conexão de ${CHECK_STEP} para ${SPLIT}. ${PROBLEM_TAG}`),
    ).toHaveCount(1);
    const arrow = canvas(page).locator(
      '.react-flow__arrowhead polyline.arrowclosed',
    );
    expect(await styleOf(arrow.first(), 'fill')).not.toBe('none');
  });

  test('a ligação arrastada sobre um ponto que a recusa é contínua, com seta e o motivo', async ({
    page,
    processes,
  }) => {
    await openLinesEditor({ page, processes });
    const start = await boxOf(port(page, 'Saída de Início'));
    const end = await boxOf(port(page, `Entrada de ${SPLIT}`));

    await page.mouse.move(
      start.x + start.width / 2,
      start.y + start.height / 2,
    );
    await page.mouse.down();
    await page.mouse.move(end.x + end.width / 2, end.y + end.height / 2, {
      steps: DRAG_STEPS,
    });

    const line = canvas(page).locator('.process-connection-line--invalid');
    await expect(line).toHaveCSS('stroke-dasharray', 'none');
    await expect(line).toHaveCSS('stroke-width', '3px');
    await expect(line).toHaveAttribute('marker-end', /^url\(/);
    await expect(
      canvas(page).locator('.process-connection-reason'),
    ).toBeVisible();
    await page.mouse.up();
  });

  test('o erro e o aviso têm contorno contínuo fora da borda, com ícone e texto', async ({
    page,
    processes,
  }) => {
    await openEditorWithProblems({ page, processes });

    for (const id of [EMBEDDED_ID, CHECK_ID]) {
      const block = blockOf(canvas(page), id);
      await expect(block).toHaveCSS('outline-style', 'solid');
      await expect(block).toHaveCSS('outline-offset', '2px');
      const marker = block.locator('.process-block__issue');
      await expect(marker.locator('svg')).toBeVisible();
      await expect(marker).toContainText('Problemas: ');
    }
  });

  test('a Anotação é um retângulo aberto à direita, com o texto dentro', async ({
    page,
    processes,
  }) => {
    await openLinesEditor({ page, processes });

    const note = noteOf(canvas(page));

    await expectOpenRectangle(note);
    await expect(note).toHaveText(NOTE);
    await expect(note.locator('.process-symbol')).toHaveCount(0);
  });

  test('a ligação de dados é pontilhada, com a seta aberta', async ({
    page,
    processes,
  }) => {
    await openLinesEditor({ page, processes });

    const lines = dataLinesOf(canvas(page));

    await expect(lines).toHaveCount(2);
    await expectDottedDataLine(lines.first());
    await expectDottedDataLine(lines.last());
  });

  test('a cor da linha e o fundo seguem o tema, e o traço não muda', async ({
    page,
    processes,
  }) => {
    await openEditorWithProblems({ page, processes });
    const note = noteOf(canvas(page));
    const task = blockOf(canvas(page), CHECK_ID);
    await chooseTheme(page, LIGHT);
    const lightLine = await styleOf(note, 'border-left-color');
    const lightFill = await styleOf(task, 'background-color');

    await chooseTheme(page, DARK);

    await expect(note).not.toHaveCSS('border-left-color', lightLine);
    await expect(task).not.toHaveCSS('background-color', lightFill);
    expect(await strayLines(canvas(page))).toEqual([]);
    await expectThinEvenBorder(task);
    await expectOpenRectangle(note);
  });
});

test.describe('processos: linhas do diagrama da execução', () => {
  test('as ligações do bloco selecionado são contínuas e dizem "Chega" e "Sai"', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    processes.seed(linesProcess());
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: LINES_PROCESS_ID },
    });
    runs.script({ processId: LINES_PROCESS_ID, stops: [[CHECK_ID]] });
    const runId = runs.startOnCard({
      cardId: CARD_ID,
      bindingKey: LINES_PROCESS_ID,
    });
    await page.goto(`/processos/execucao?run=${runId}`);
    await expectCurrentStep({ page, step: CHECK_STEP });
    const diagram = runDiagram(page);

    await openCurrentStep({ page, step: CHECK_STEP });

    await expect(diagram.getByText('Chega', { exact: true })).toBeVisible();
    await expect(diagram.getByText('Sai', { exact: true })).toBeVisible();
    await expectSolidFlow(lineOf(diagram, `start-out-${CHECK_ID}`));
    await expectSolidFlow(lineOf(diagram, REFUSED_FLOW_ID));
    expect(await strayLines(diagram)).toEqual([]);
    await expectThinEvenBorder(blockOf(diagram, CHECK_ID));
    await expectThinEvenBorder(diamondOf(nodeIn(diagram, WAITING_JOIN_ID)));
    await expectOpenRectangle(noteOf(diagram));
  });

  test('a espera e a borda acionada têm contorno contínuo por fora, com selo', async ({
    page,
    processes,
  }) => {
    processes.answerSimulation(everyMarkSimulation);
    await openLinesEditor({ page, processes });

    await openSimulation(page);

    const diagram = runDiagram(page);
    for (const shape of [
      diamondOf(nodeIn(diagram, WAITING_JOIN_ID)),
      circleOf(nodeIn(diagram, RAISED_ID)),
    ]) {
      await expect(shape).toHaveCSS('outline-style', 'solid');
      await expect(shape).toHaveCSS('outline-offset', '3px');
    }
    for (const mark of ['Em espera', 'Borda acionada']) {
      const badge = diagram.getByText(mark, { exact: true });
      await expect(badge).toBeVisible();
      await expect(badge.locator('svg')).toBeVisible();
    }
    expect(await strayLines(diagram)).toEqual([]);
  });
});

test.describe('processos: realces dos blocos em cada tema', () => {
  for (const theme of [LIGHT, DARK]) {
    test(`no tema ${theme.label.toLowerCase()}, o bloco selecionado mostra o anel, o aviso e o nome`, async ({
      page,
      processes,
    }) => {
      await openEditorWithProblems({ page, processes });
      await chooseTheme(page, theme);
      const block = blockOf(canvas(page), CHECK_ID);

      await block.click();

      await expect
        .poll(() => ringContrastOf(block))
        .toBeGreaterThanOrEqual(MIN_STATE_CONTRAST);
      await expect(block).toHaveCSS('outline-style', 'solid');
      const marker = block.locator('.process-block__issue');
      await expect(marker.locator('svg')).toBeVisible();
      await expect(marker).toContainText('Problemas: ');
      await expect(block).toContainText(CHECK_STEP);
    });

    test(`no tema ${theme.label.toLowerCase()}, o bloco selecionado no diagrama da execução mostra o anel e o selo`, async ({
      page,
      processes,
    }) => {
      processes.answerSimulation(everyMarkSimulation);
      await openLinesEditor({ page, processes });
      await chooseTheme(page, theme);
      await openSimulation(page);
      const diagram = runDiagram(page);
      const join = diamondOf(nodeIn(diagram, WAITING_JOIN_ID));

      await join.click();

      await expect
        .poll(() => ringContrastOf(join))
        .toBeGreaterThanOrEqual(MIN_STATE_CONTRAST);
      const badge = diagram.getByText('Em espera', { exact: true });
      await expect(badge.locator('svg')).toBeVisible();
      expect(await contrastOf(badge)).toBeGreaterThanOrEqual(MIN_TEXT_CONTRAST);
    });
  }
});

test.describe('processos: legendas das linhas', () => {
  for (const theme of [LIGHT, DARK]) {
    test(`no tema ${theme.label.toLowerCase()}, o erro e o aviso se leem na lista de problemas do painel`, async ({
      page,
      processes,
    }) => {
      await openEditorWithProblems({ page, processes });
      await chooseTheme(page, theme);

      for (const name of [
        'Erro: Cotar não tem desenho.',
        'Aviso: A tarefa não tem papel responsável.',
      ]) {
        const problem = properties(page).getByRole('button', { name });
        await expect
          .poll(() => contrastOf(problem))
          .toBeGreaterThanOrEqual(MIN_TEXT_CONTRAST);
      }
    });

    test(`no tema ${theme.label.toLowerCase()}, a etiqueta do problema se lê no canvas e na legenda do editor`, async ({
      page,
      processes,
    }) => {
      await openEditorWithProblems({ page, processes });
      await chooseTheme(page, theme);

      const tag = canvas(page).getByText(PROBLEM_TAG);
      expect(await contrastOf(tag)).toBeGreaterThanOrEqual(MIN_TEXT_CONTRAST);

      await page
        .getByLabel(`Inserir bloco na conexão de Início para ${CHECK_STEP}`)
        .click();
      const sample = page
        .getByRole('list', { name: 'Legenda das conexões' })
        .getByText('Problema', { exact: true });
      await expect(sample).toBeVisible();
      expect(await contrastOf(sample)).toBeGreaterThanOrEqual(
        MIN_TEXT_CONTRAST,
      );
    });

    test(`no tema ${theme.label.toLowerCase()}, os selos e as etiquetas da legenda do diagrama se leem`, async ({
      page,
      processes,
    }) => {
      processes.answerSimulation(everyMarkSimulation);
      await openLinesEditor({ page, processes });
      await chooseTheme(page, theme);

      await openSimulation(page);

      const legend = page.getByRole('list', { name: 'Legenda do diagrama' });
      for (const text of [
        'Etapa atual',
        'Em espera',
        'Concluída',
        'Borda acionada',
        'Sai',
        'Chega',
      ]) {
        const entry = legend.getByText(text, { exact: true });
        await expect(entry).toBeVisible();
        expect(await contrastOf(entry)).toBeGreaterThanOrEqual(
          MIN_TEXT_CONTRAST,
        );
      }
      expect(await strayLines(legend)).toEqual([]);
    });
  }
});
