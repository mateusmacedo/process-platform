import { expect, type Locator } from '@playwright/test';

/** O que o teste usa do estilo e do elemento; o tsconfig do e2e não carrega os tipos do DOM. */
interface StyleLike {
  getPropertyValue(property: string): string;
}

interface ElementLike {
  readonly parentElement: ElementLike | null;
  getAttribute(name: string): string | null;
  matches(selector: string): boolean;
  querySelectorAll(selector: string): Iterable<ElementLike>;
}

interface BrowserLike {
  getComputedStyle(element: ElementLike, part?: string): StyleLike;
}

/** O valor calculado de uma propriedade de estilo do elemento. */
export async function styleOf(
  element: Locator,
  property: string,
): Promise<string> {
  return element.evaluate((node: ElementLike, name: string) => {
    const browser = globalThis as unknown as BrowserLike;
    return browser.getComputedStyle(node).getPropertyValue(name);
  }, property);
}

/**
 * O que se lê de cada elemento; o reservado é a borda tracejada do evento que não interrompe a atividade e a linha
 * pontilhada da ligação de dados, no diagrama e na amostra da legenda.
 */
const LINE_SCAN = {
  reserved:
    '.process-exception--non-interrupting, .process-symbol--non-interrupting, .process-edge--data .react-flow__edge-path, .process-flow-symbol__line--data',
  parts: ['', '::before', '::after'],
  properties: [
    'border-top-style',
    'border-right-style',
    'border-bottom-style',
    'border-left-style',
    'outline-style',
    'stroke-dasharray',
  ],
};

type LineScan = typeof LINE_SCAN;

/**
 * Cada linha tracejada, pontilhada ou dupla do diagrama fora do uso que o BPMN reserva, com a classe do elemento, para a
 * falha dizer qual é. Lê o estilo calculado de todo elemento, inclusive o dos desenhados antes e depois do conteúdo.
 */
export async function strayLines(diagram: Locator): Promise<string[]> {
  return diagram.evaluate((root: ElementLike, scan: LineScan) => {
    const browser = globalThis as unknown as BrowserLike;
    const interrupted = /dashed|dotted|double|\d/;
    const found: string[] = [];
    for (const element of [root, ...root.querySelectorAll('*')]) {
      if (element.matches(scan.reserved)) {
        continue;
      }
      for (const part of scan.parts) {
        const style = browser.getComputedStyle(element, part);
        for (const property of scan.properties) {
          const value = style.getPropertyValue(property);
          if (interrupted.test(value)) {
            const name = element.getAttribute('class');
            found.push(`${name}${part} ${property}: ${value}`);
          }
        }
      }
    }
    return found;
  }, LINE_SCAN);
}

const SIDES = ['top', 'right', 'bottom', 'left'] as const;

/** Confere a linha simples e fina do elemento, com o mesmo traço e a mesma cor nos quatro lados. */
export async function expectThinEvenBorder(element: Locator): Promise<void> {
  const colors = new Set<string>();
  for (const side of SIDES) {
    await expect(element).toHaveCSS(`border-${side}-style`, 'solid');
    await expect(element).toHaveCSS(`border-${side}-width`, '1px');
    colors.add(await styleOf(element, `border-${side}-color`));
  }
  expect([...colors]).toHaveLength(1);
}

/** Confere o retângulo aberto à direita, em linha simples contínua. */
export async function expectOpenRectangle(element: Locator): Promise<void> {
  for (const side of ['top', 'bottom', 'left']) {
    await expect(element).toHaveCSS(`border-${side}-style`, 'solid');
    await expect(element).toHaveCSS(`border-${side}-width`, '1px');
  }
  await expect(element).toHaveCSS('border-right-style', 'none');
  await expect(element).toHaveCSS('border-right-width', '0px');
}

/** O bloco de um diagrama, pelo id dele no desenho. */
export function blockOf(diagram: Locator, id: string): Locator {
  return diagram.locator(`.react-flow__node[data-id="${id}"] > .process-block`);
}

/** A Anotação de um diagrama. */
export function noteOf(diagram: Locator): Locator {
  return diagram.locator('.process-annotation');
}

/** As linhas das ligações de dados de um diagrama. */
export function dataLinesOf(diagram: Locator): Locator {
  return diagram.locator('.process-edge--data .react-flow__edge-path');
}

/** A linha de uma ligação de um diagrama, pelo id dela no desenho. */
export function lineOf(diagram: Locator, id: string): Locator {
  return diagram.locator(
    `.react-flow__edge[data-id="${id}"] .react-flow__edge-path`,
  );
}

/** Confere a linha pontilhada de uma ligação de dados, com a seta aberta na ponta. */
export async function expectDottedDataLine(line: Locator): Promise<void> {
  await expect(line).not.toHaveCSS('stroke-dasharray', 'none');
  await expect(line).toHaveAttribute('marker-end', /type=arrow(&|')/);
}

/** Confere a linha contínua de uma ligação, com a espessura do realce e a seta cheia na ponta. */
export async function expectSolidFlow(line: Locator): Promise<void> {
  await expect(line).toHaveCSS('stroke-dasharray', 'none');
  await expect(line).toHaveCSS('stroke-width', '3px');
  await expect(line).toHaveAttribute('marker-end', /arrowclosed/);
}

/** O que `channelsOf` lê de uma cor calculada: vermelho, verde e azul de 0 a 255 e a opacidade de 0 a 1. */
type Channels = readonly [number, number, number, number];

/** O que não é pintado, como a sombra `none`. */
const NO_COLOR: Channels = [0, 0, 0, 0];

function channelsOf(color: string): Channels {
  const [channels] = color.match(/\([^)]*\)/) ?? [];
  if (channels === undefined) {
    return NO_COLOR;
  }
  const numbers = (channels.match(/[\d.]+/g) ?? []).map(Number);
  const [red = 0, green = 0, blue = 0, alpha = 1] = numbers;
  return [red, green, blue, alpha];
}

/** A luminância de um canal, pela fórmula de contraste do WCAG 2. */
function linear(channel: number): number {
  const share = channel / 255;
  return share <= 0.04045 ? share / 12.92 : ((share + 0.055) / 1.055) ** 2.4;
}

function luminance([red, green, blue]: Channels): number {
  return 0.2126 * linear(red) + 0.7152 * linear(green) + 0.0722 * linear(blue);
}

/** A cor que se vê quando `front`, com a opacidade dela, fica sobre um fundo opaco. */
function painted(front: Channels, back: Channels): Channels {
  const [red, green, blue, alpha] = front;
  const mix = (over: number, under: number) =>
    over * alpha + under * (1 - alpha);
  return [mix(red, back[0]), mix(green, back[1]), mix(blue, back[2]), 1];
}

interface PaintedPart {
  readonly property: 'color' | 'box-shadow';
  /** Se a parte é pintada fora do elemento, sobre o fundo de quem o contém. */
  readonly outside: boolean;
}

/** O contraste entre uma parte do elemento e o primeiro fundo atrás dela, de 1 a 21. */
async function contrastOfPart(
  element: Locator,
  part: PaintedPart,
): Promise<number> {
  const colors = await element.evaluate(
    (node: ElementLike, { property, outside }: PaintedPart) => {
      const browser = globalThis as unknown as BrowserLike;
      const clear = 'rgba(0, 0, 0, 0)';
      let background = clear;
      let behind: ElementLike | null = outside ? node.parentElement : node;
      while (behind !== null && background === clear) {
        const style = browser.getComputedStyle(behind);
        background = style.getPropertyValue('background-color');
        behind = behind.parentElement;
      }
      const front = browser.getComputedStyle(node).getPropertyValue(property);
      return { front, background };
    },
    part,
  );
  const background = channelsOf(colors.background);
  const front = painted(channelsOf(colors.front), background);
  const [darker, lighter] = [luminance(front), luminance(background)].sort(
    (left, right) => left - right,
  );
  return (lighter + 0.05) / (darker + 0.05);
}

/** O contraste entre o texto do elemento e o primeiro fundo atrás dele, de 1 a 21. */
export async function contrastOf(element: Locator): Promise<number> {
  return contrastOfPart(element, { property: 'color', outside: false });
}

/** O contraste entre o anel em volta do elemento e o fundo do diagrama, de 1 a 21; sem anel, 1. */
export async function ringContrastOf(element: Locator): Promise<number> {
  return contrastOfPart(element, { property: 'box-shadow', outside: true });
}
