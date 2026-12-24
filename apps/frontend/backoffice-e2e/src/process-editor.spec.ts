import { expect, type Locator, type Page } from '@playwright/test';

import { dragBetween } from './flow-drag';
import { viewportOf } from './support/flow-geometry';
import {
  canvas,
  issueStatus,
  lanes,
  nodes,
  openEditor,
  port,
  toolbar,
} from './support/process-editor-screen';
import { missingConnections } from './support/process-service/validation-answers';
import { test } from './support/session-test';
import { openByMenu } from './support/side-menu';
import { openThemeMenu } from './theme-menu';

// WHY: com a largura padrão o canvas fica estreito, e o bloco solto cairia em cima dos blocos do exemplo.
test.use({ viewport: { width: 1600, height: 1000 } });

/**
 * Cor de fundo do cartão da página, que usa a mesma variável do tema (`--cui-body-bg`) que o canvas.
 *
 * WHY: o tsconfig do e2e não carrega os tipos do DOM; a expressão em texto roda no navegador sem precisar deles.
 */
async function cardBackground(page: Page): Promise<string> {
  return page.evaluate<string>(
    "getComputedStyle(document.querySelector('.process-editor').closest('.card')).backgroundColor",
  );
}

interface Grip {
  readonly x: number;
  readonly y: number;
}

/**
 * Um ponto da alça da primeira raia dentro do canvas. WHY: a alça tem a altura da raia, que pode passar da área visível,
 * então o centro dela pode ficar fora do canvas; o ponto usado fica logo abaixo do topo visível da alça.
 */
async function laneGrip(page: Page): Promise<Grip> {
  const handle = await page
    .getByRole('separator', { name: 'Largura da raia Raia 1' })
    .boundingBox();
  const area = await canvas(page).boundingBox();
  if (!handle || !area) {
    throw new Error('A alça da raia não está na tela.');
  }
  return {
    x: handle.x + handle.width / 2,
    y: Math.max(handle.y, area.y) + 24,
  };
}

/**
 * Ajusta o canvas à tela.
 *
 * WHY: nesta janela o Fim abre abaixo da área visível do canvas; a ligação arrastada até lá faz o canvas rolar sozinho
 * no meio do gesto, e às vezes a ponta é solta fora da porta e abre a escolha de um bloco novo.
 */
async function fitCanvasSoEndIsVisible(page: Page) {
  await toolbar(page).getByRole('button', { name: 'Ajustar à tela' }).click();
}

/**
 * Arrasta da saída da Etapa até a entrada da Primeira etapa.
 *
 * NOTE: a Etapa já tem a saída ligada e a Primeira etapa já tem entrada, então o editor recusa a conexão.
 */
async function dragIntoOccupiedPorts(page: Page) {
  await dragBetween({
    page,
    from: port(page, 'Saída de Etapa'),
    to: port(page, 'Entrada de Primeira etapa'),
  });
}

/** Solta um bloco da biblioteca numa área vazia do canvas, à direita do exemplo. */
async function dropBlock(page: Page, label: string) {
  const item = page
    .getByRole('region', { name: 'Blocos' })
    .getByRole('listitem')
    .filter({ hasText: new RegExp(`^${label}`) });
  await item.dragTo(canvas(page), { targetPosition: { x: 640, y: 140 } });
}

test.describe('editor de processos', () => {
  test('abre pelo menu lateral com biblioteca, canvas e propriedades', async ({
    page,
  }) => {
    await page.goto('/');
    await openByMenu({ page, group: 'Processos', item: 'Editor' });

    await expect(page).toHaveTitle(/^Processos · .+/);
    await expect(
      page.getByRole('heading', { level: 1, name: 'Editor de processos' }),
    ).toBeVisible();
    await expect(page.getByLabel('breadcrumb')).toContainText('Processos');
    await expect(
      page.getByRole('main').getByText('Beta', { exact: true }),
    ).toBeVisible();
    await expect(page.getByRole('region', { name: 'Blocos' })).toBeVisible();
    await expect(
      page.getByRole('region', { name: 'Propriedades' }),
    ).toBeVisible();
    await expect(issueStatus(page)).toHaveText('Sem problemas');
  });

  test('arrasta um bloco, conecta, recusa conexão inválida e desfaz', async ({
    page,
    processes,
  }) => {
    processes.answerValidation(missingConnections);
    await openEditor(page);

    await dropBlock(page, 'Etapa');
    await expect(port(page, 'Entrada de Etapa')).toHaveCount(1);
    await expect(issueStatus(page)).toHaveText('2 problemas: 2 erros');
    await fitCanvasSoEndIsVisible(page);

    await dragBetween({
      page,
      from: port(page, 'Saída de Etapa'),
      to: port(page, 'Entrada de Fim'),
    });
    await expect(issueStatus(page)).toHaveText('1 problema: 1 erro');

    await dragIntoOccupiedPorts(page);
    await expect(issueStatus(page)).toHaveText('1 problema: 1 erro');
    await expect(canvas(page).locator('.react-flow__edge')).toHaveCount(3);
    await expect(
      page.getByRole('alert').filter({ hasText: 'Conexão recusada' }),
    ).toHaveText(
      'Conexão recusada: o ponto de saída já está ligado a outro bloco.',
    );

    await page.getByRole('button', { name: 'Desfazer' }).click();
    await expect(issueStatus(page)).toHaveText('2 problemas: 2 erros');
    await page.getByRole('button', { name: 'Refazer' }).click();
    await expect(issueStatus(page)).toHaveText('1 problema: 1 erro');
  });

  test('insere pelo botão da biblioteca e edita pelo painel', async ({
    page,
  }) => {
    await openEditor(page);

    await page
      .getByRole('button', { name: 'Inserir Decisão exclusiva' })
      .click();
    const properties = page.getByRole('region', { name: 'Propriedades' });
    await properties.getByLabel('Título').fill('Aprovado?');
    await properties.getByRole('button', { name: 'Adicionar ramo' }).click();

    await expect(
      canvas(page).getByText('Aprovado?', { exact: true }),
    ).toBeVisible();
    await expect(
      canvas(page).getByText('Caminho 3', { exact: true }),
    ).toBeVisible();
    await expect(page.getByLabel('Ramo Caminho 3 de Aprovado?')).toHaveCount(1);
  });

  test('aproxima o canvas pelo controle de zoom', async ({ page }) => {
    await openEditor(page);
    const viewport = canvas(page).locator('.react-flow__viewport');
    const before = await viewport.getAttribute('style');

    await page.getByRole('button', { name: 'Aumentar o zoom' }).click();

    await expect(viewport).not.toHaveAttribute('style', before ?? '');
  });
});

test.describe('editor de processos: canvas', () => {
  test('insere em cascata quando o botão + é usado em seguida', async ({
    page,
  }) => {
    await openEditor(page);
    await expect(nodes(page)).toHaveCount(3);

    await page.getByRole('button', { name: 'Inserir Etapa' }).click();
    await page.getByRole('button', { name: 'Inserir Etapa' }).click();

    await expect(nodes(page)).toHaveCount(5);
    const first = await nodes(page).nth(3).boundingBox();
    const second = await nodes(page).nth(4).boundingBox();
    if (!first || !second) {
      throw new Error('Os blocos inseridos não estão na tela.');
    }
    const stepX = second.x - first.x;
    const stepY = second.y - first.y;
    expect(stepX).toBeGreaterThan(0);
    expect(stepY).toBeCloseTo(stepX, 0);
  });

  test('mostra os blocos do processo no minimapa', async ({ page }) => {
    await openEditor(page);

    const minimap = page.getByLabel('Minimapa');

    await expect(minimap).toBeVisible();
    await expect(minimap.locator('.react-flow__minimap-node')).toHaveCount(3);
  });

  test('pinta o canvas com as cores do tema escolhido no painel', async ({
    page,
  }) => {
    await openEditor(page);
    const lightBackground = await cardBackground(page);
    await expect(canvas(page)).toHaveCSS('background-color', lightBackground);

    await openThemeMenu(page);
    await page.getByRole('button', { name: 'Escuro' }).click();

    await expect(page.locator('html')).toHaveAttribute(
      'data-coreui-theme',
      'dark',
    );
    const darkBackground = await cardBackground(page);
    expect(darkBackground).not.toBe(lightBackground);
    await expect(canvas(page)).toHaveCSS('background-color', darkBackground);
  });

  test('a borda da raia se arrasta para mudar a largura, e o painel acompanha', async ({
    page,
  }) => {
    await openEditor(page);
    await page.getByRole('button', { name: 'Adicionar raia' }).click();
    const handle = page.getByRole('separator', {
      name: 'Largura da raia Raia 1',
    });
    const width = page.getByLabel('Largura da raia 1, em pixels');
    await expect(width).toHaveValue('256');
    const grip = await laneGrip(page);

    await page.mouse.move(grip.x, grip.y);
    await page.mouse.down();
    await page.mouse.move(grip.x + 120, grip.y, { steps: 10 });
    await page.mouse.up();

    await expect
      .poll(async () => Number(await handle.getAttribute('aria-valuenow')))
      .toBeGreaterThan(256);
    await expect(width).not.toHaveValue('256');

    await width.fill('320');
    await expect(handle).toHaveAttribute('aria-valuenow', '320');
  });
});

interface Box {
  readonly x: number;
  readonly y: number;
  readonly width: number;
  readonly height: number;
}

async function boxOf(locator: Locator): Promise<Box> {
  const box = await locator.boundingBox();
  if (!box) {
    throw new Error('O elemento não está na tela.');
  }
  return box;
}

async function openEditorWithLane(page: Page) {
  await openEditor(page);
  await page.getByRole('button', { name: 'Adicionar raia' }).click();
  await expect(lanes(page)).toHaveCount(1);
}

/** Quanto o nome pode ficar abaixo do topo da raia na tela: a borda, ampliada pelo zoom. */
const NAME_TOP_MAX_GAP = 3;
/** Quanto a raia sobe acima do primeiro bloco, em pixels do canvas. */
const LANE_MARGIN = 64;
/**
 * Onde a raia termina quando os blocos acabam antes, em pixels do canvas a partir de y = 0, que no processo da base é o
 * topo do Início.
 */
const LANE_MIN_BOTTOM = 480;
/** WHY: a conta junta as caixas de dois elementos, e cada uma pode vir arredondada em até um pixel da tela. */
const ROUNDING_TOLERANCE = 2;

test.describe('editor de processos: forma da raia', () => {
  test('o nome fica dentro da raia, no topo, acima dos blocos', async ({
    page,
  }) => {
    await openEditorWithLane(page);

    const lane = await boxOf(lanes(page));
    const name = await boxOf(lanes(page).getByText('Raia 1'));

    expect(name.x).toBeGreaterThanOrEqual(lane.x);
    expect(name.x + name.width).toBeLessThanOrEqual(lane.x + lane.width);
    expect(name.y).toBeGreaterThanOrEqual(lane.y);
    expect(name.y - lane.y).toBeLessThanOrEqual(NAME_TOP_MAX_GAP);
    for (const node of await nodes(page).all()) {
      const block = await boxOf(node);
      expect(block.y).toBeGreaterThanOrEqual(name.y + name.height);
      expect(block.y + block.height).toBeLessThanOrEqual(lane.y + lane.height);
    }
  });

  test('a raia fecha nas quatro bordas, em linha simples e cantos retos', async ({
    page,
  }) => {
    await openEditorWithLane(page);
    const lane = lanes(page);

    for (const side of ['top', 'right', 'bottom', 'left']) {
      await expect(lane).toHaveCSS(`border-${side}-style`, 'solid');
      await expect(lane).toHaveCSS(`border-${side}-width`, '1px');
    }
    for (const corner of [
      'top-left',
      'top-right',
      'bottom-right',
      'bottom-left',
    ]) {
      await expect(lane).toHaveCSS(`border-${corner}-radius`, '0px');
    }

    const { zoom } = await viewportOf(page);
    const start = await boxOf(nodes(page).filter({ hasText: 'Início' }));
    const box = await boxOf(lane);
    const above = start.y - box.y;
    const below = box.y + box.height - start.y;
    expect(Math.abs(above - LANE_MARGIN * zoom)).toBeLessThanOrEqual(
      ROUNDING_TOLERANCE,
    );
    expect(Math.abs(below - LANE_MIN_BOTTOM * zoom)).toBeLessThanOrEqual(
      ROUNDING_TOLERANCE,
    );
  });

  test('nenhuma linha separa o nome do conteúdo da raia', async ({ page }) => {
    await openEditorWithLane(page);

    const name = lanes(page).getByText('Raia 1');

    await expect(name).toHaveCSS('border-bottom-style', 'none');
    await expect(name).toHaveCSS('box-shadow', 'none');
    await expect(name).toHaveCSS('background-color', 'rgba(0, 0, 0, 0)');
    await expect(lanes(page).locator(':scope > *')).toHaveCount(1);
  });
});

/**
 * Folga entre o fim do canvas e o rodapé: só o espaçamento do cartão e da página.
 *
 * NOTE: a altura do canvas é o que sobra abaixo do seletor de processos, da barra do rascunho e da barra de ações; o
 * que importa é ele ir até o rodapé, sem sobra de tela embaixo.
 */
const CANVAS_FOOTER_MAX_GAP = 48;
/** Em 900 px de altura, o canvas fica com pelo menos 40% da janela. */
const CANVAS_MIN_HEIGHT = 360;

test.describe('editor de processos: tela larga', () => {
  test.use({ viewport: { width: 1440, height: 900 } });

  test('cabe na janela, com o canvas indo até o fim da página', async ({
    page,
  }) => {
    await openEditor(page);

    const box = await canvas(page).boundingBox();
    if (!box) {
      throw new Error('O canvas não está na tela.');
    }
    const footer = await page.getByRole('contentinfo').boundingBox();
    if (!footer) {
      throw new Error('O rodapé não está na tela.');
    }
    expect(footer.y + footer.height).toBeLessThanOrEqual(900);
    const gapToFooter = footer.y - (box.y + box.height);
    expect(gapToFooter).toBeGreaterThanOrEqual(0);
    expect(gapToFooter).toBeLessThanOrEqual(CANVAS_FOOTER_MAX_GAP);
    expect(box.height).toBeGreaterThan(CANVAS_MIN_HEIGHT);
  });
});

test.describe('editor de processos: tela estreita', () => {
  test.use({ viewport: { width: 390, height: 844 } });

  test('empilha biblioteca, canvas e propriedades', async ({ page }) => {
    await openEditor(page);

    const palette = await page
      .getByRole('region', { name: 'Blocos' })
      .boundingBox();
    const flow = await canvas(page).boundingBox();
    const properties = await page
      .getByRole('region', { name: 'Propriedades' })
      .boundingBox();
    if (!palette || !flow || !properties) {
      throw new Error('Biblioteca, canvas ou propriedades fora da tela.');
    }
    expect(palette.y).toBeLessThan(flow.y);
    expect(flow.y).toBeLessThan(properties.y);
  });
});
