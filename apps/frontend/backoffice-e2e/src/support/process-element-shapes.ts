import { expect, type Locator, type Page } from '@playwright/test';

import { openThemeMenu } from '../theme-menu';
import {
  type BorderPlace,
  type BorderPointParams,
  borderOnCanvas,
  borderOnScreen,
  type FlowPoint,
  flowPosition,
} from './flow-geometry';
import { openEditor } from './process-editor-screen';
import type { ProcessWorld } from './process-service/world';
import {
  ACTIVITY_IDS,
  DECISION,
  EVENT_IDS,
  EXCEPTION_IDS,
  GATEWAY_IDS,
  SHAPES_PROCESS_ID,
  shapesProcess,
} from './process-shapes-sample';

/** A caixa nominal de um bloco e o tamanho das formas, em pixels do canvas, como o painel as desenha. */
const BLOCK_BOX = { width: 180, height: 64 } as const;
const EVENT_SIZE = 40;
const GATEWAY_SIZE = 56;
/** O giro de 45 graus do losango, como o navegador escreve a matriz. */
const ROTATED =
  /^matrix\(0\.7071\d*, 0\.7071\d*, -0\.7071\d*, 0\.7071\d*, 0, 0\)$/;

export interface OpenShapesParams {
  readonly page: Page;
  readonly processes: ProcessWorld;
}

/** Abre no editor o processo com um bloco de cada tipo. */
export async function openShapesEditor({
  page,
  processes,
}: OpenShapesParams): Promise<void> {
  processes.seed(shapesProcess());
  await openEditor(page, {
    address: `/processos?processo=${SHAPES_PROCESS_ID}`,
    block: DECISION,
  });
}

/** Os dois temas do painel: a opção no menu do cabeçalho e o valor de `data-coreui-theme`. */
export const PANEL_THEMES = [
  { label: 'Claro', name: 'light' },
  { label: 'Escuro', name: 'dark' },
] as const;

export type PanelTheme = (typeof PANEL_THEMES)[number];

export async function chooseTheme(
  page: Page,
  theme: PanelTheme,
): Promise<void> {
  await openThemeMenu(page);
  await page.getByRole('button', { name: theme.label, exact: true }).click();
  await expect(page.locator('html')).toHaveAttribute(
    'data-coreui-theme',
    theme.name,
  );
}

/** O bloco de um diagrama, pelo id dele no desenho. */
export function nodeIn(diagram: Locator, id: string): Locator {
  return diagram.locator(`.react-flow__node[data-id="${id}"]`);
}

/** A forma de um evento ou de um desvio, dentro da caixa do bloco; a atividade não tem, porque a forma é o bloco. */
export function shapeOf(node: Locator): Locator {
  return node.locator('.process-shape');
}

/** O círculo de um evento. */
export function circleOf(node: Locator): Locator {
  return shapeOf(node).locator(':scope > .process-symbol');
}

/** O losango de um desvio. */
export function diamondOf(node: Locator): Locator {
  return shapeOf(node).locator('.process-symbol__diamond');
}

/** O retângulo de uma atividade, que é o próprio bloco. */
export function activityOf(node: Locator): Locator {
  return node.locator('.process-activity');
}

/** O texto do bloco: o tipo, o nome e o detalhe. */
export function textOf(node: Locator): Locator {
  return node.locator('.process-block__text');
}

/** O que o teste usa do elemento; o tsconfig do e2e não carrega os tipos do DOM. */
interface PlacedElement {
  readonly offsetLeft: number;
  readonly offsetTop: number;
  readonly offsetWidth: number;
  readonly offsetHeight: number;
}

/** Uma caixa em pixels do canvas, sem o zoom. */
export interface ShapeFrame extends FlowPoint {
  readonly width: number;
  readonly height: number;
}

/** O lugar e o tamanho de um elemento desenhado dentro do bloco, a partir do canto do bloco. */
export async function frameInBlock(element: Locator): Promise<ShapeFrame> {
  return element.evaluate((placed: PlacedElement) => ({
    x: placed.offsetLeft,
    y: placed.offsetTop,
    width: placed.offsetWidth,
    height: placed.offsetHeight,
  }));
}

interface StyleLike {
  getPropertyValue(property: string): string;
}

interface BrowserLike {
  getComputedStyle(element: PlacedElement, part?: string): StyleLike;
}

interface WantedStyle {
  /** O que o CSS desenha antes ou depois do conteúdo do elemento. */
  readonly part: '::before' | '::after';
  readonly property: string;
}

export interface PartStyleParams extends WantedStyle {
  readonly element: Locator;
}

/** O estilo calculado do que o CSS desenha antes ou depois do conteúdo do elemento. */
export async function partStyleOf({
  element,
  part,
  property,
}: PartStyleParams): Promise<string> {
  return element.evaluate(
    (node: PlacedElement, wanted: WantedStyle) => {
      const browser = globalThis as unknown as BrowserLike;
      const style = browser.getComputedStyle(node, wanted.part);
      return style.getPropertyValue(wanted.property);
    },
    { part, property },
  );
}

type RoundOrDiamond = 'circle' | 'diamond';

interface OutlineInsetParams {
  readonly figure: RoundOrDiamond;
  /** A posição no lado da caixa da forma, de 0 a 1. */
  readonly at: number;
}

/** Quanto a borda da forma recua da caixa dela naquele ponto do lado, em fração do tamanho da forma. */
function outlineInset({ figure, at }: OutlineInsetParams): number {
  const toMiddle = Math.abs(at - 0.5);
  if (figure === 'diamond') {
    return toMiddle;
  }
  return 0.5 - Math.sqrt(0.25 - toMiddle ** 2);
}

interface PlaceOnOutlineParams {
  readonly figure: RoundOrDiamond;
  readonly frame: ShapeFrame;
  readonly place: BorderPlace;
}

function placeOnOutline(params: PlaceOnOutlineParams): FlowPoint {
  const { figure, frame, place } = params;
  const { side, at } = place;
  const inset = outlineInset({ figure, at });
  const depth = side === 'top' || side === 'left' ? inset : 1 - inset;
  const runsAcross = side === 'top' || side === 'bottom';
  const x = runsAcross ? at : depth;
  const y = runsAcross ? depth : at;
  return { x: frame.x + frame.width * x, y: frame.y + frame.height * y };
}

async function figureOf(node: Locator): Promise<RoundOrDiamond> {
  return (await diamondOf(node).count()) > 0 ? 'diamond' : 'circle';
}

/** O lugar da borda da forma do bloco em coordenadas do canvas: do círculo, do losango ou do retângulo. */
export async function outlineOnCanvas({
  node,
  place,
}: BorderPointParams): Promise<FlowPoint> {
  const shape = shapeOf(node);
  if ((await shape.count()) === 0) {
    return borderOnCanvas({ node, place });
  }
  const origin = await flowPosition(node);
  const { x, y, width, height } = await frameInBlock(shape);
  const frame = { x: origin.x + x, y: origin.y + y, width, height };
  return placeOnOutline({ figure: await figureOf(node), frame, place });
}

/** O lugar da borda da forma do bloco em pixels da página, para o mouse. */
export async function outlineOnScreen({
  node,
  place,
}: BorderPointParams): Promise<FlowPoint> {
  const shape = shapeOf(node);
  if ((await shape.count()) === 0) {
    return borderOnScreen({ node, place });
  }
  const frame = await shape.boundingBox();
  if (frame === null) {
    throw new Error('A forma do bloco não está na tela.');
  }
  return placeOnOutline({ figure: await figureOf(node), frame, place });
}

/** O lugar da forma no centro da caixa nominal. */
function centered(size: number): ShapeFrame {
  return {
    x: (BLOCK_BOX.width - size) / 2,
    y: (BLOCK_BOX.height - size) / 2,
    width: size,
    height: size,
  };
}

/** Confere que cada bloco da amostra tem a figura do BPMN, no centro da caixa em que foi gravado. */
export async function expectBpmnShapes(diagram: Locator): Promise<void> {
  const attached = { x: 0, y: 0, width: EVENT_SIZE, height: EVENT_SIZE };
  for (const id of EVENT_IDS) {
    const node = nodeIn(diagram, id);
    const place = EXCEPTION_IDS.has(id) ? attached : centered(EVENT_SIZE);
    await expect(circleOf(node)).toHaveCSS('border-top-left-radius', '50%');
    await expect(diamondOf(node)).toHaveCount(0);
    expect(await frameInBlock(shapeOf(node))).toEqual(place);
  }
  for (const id of GATEWAY_IDS) {
    const node = nodeIn(diagram, id);
    await expect(diamondOf(node)).toHaveCSS('transform', ROTATED);
    expect(await frameInBlock(shapeOf(node))).toEqual(centered(GATEWAY_SIZE));
  }
  for (const id of ACTIVITY_IDS) {
    const node = nodeIn(diagram, id);
    await expect(activityOf(node)).toHaveCSS('border-top-left-radius', '6px');
    await expect(shapeOf(node)).toHaveCount(0);
  }
}
