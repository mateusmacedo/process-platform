import { BLOCK_SPECS } from './block-specs';
import type { BlockCategory, BlockData, BlockKind } from './blocks';
import { BLOCK_SIZE } from './geometry';
import type { PortNode } from './ports';
import {
  type Box,
  type ElementFigure,
  EVENT_SIZE,
  figureOf,
  GATEWAY_SIZE,
  type NameSide,
  nominalSize,
  type OutputPlace,
  placedOutputs,
  shapeBox,
  shapeSize,
} from './shape-geometry';

const ALL_KINDS = BLOCK_SPECS.map((spec) => spec.kind);

const FIGURE_BY_CATEGORY: Readonly<Record<BlockCategory, ElementFigure>> = {
  events: 'circle',
  activities: 'rectangle',
  gateways: 'diamond',
  data: 'sheet',
  notes: 'rectangle',
};

function nodeOf(type: BlockKind, data: Partial<BlockData> = {}): PortNode {
  return { type, data: { label: '', ...data } };
}

function splitWith(count: number): PortNode {
  const branches = Array.from({ length: count }, (_, index) => ({
    id: `branch-${index}`,
    label: `Caminho ${index}`,
  }));
  return nodeOf('decision', { branches });
}

function centerOf({ x, y, width, height }: Box) {
  return { x: x + width / 2, y: y + height / 2 };
}

function placesOf(node: PortNode): OutputPlace[] {
  return placedOutputs(node).map((output) => output.place);
}

describe('figureOf', () => {
  it('dá a todo evento o círculo, a todo desvio o losango, ao dado a folha e às atividades o retângulo', () => {
    const figures = BLOCK_SPECS.map((spec) => [spec.kind, figureOf(spec.kind)]);

    expect(figures).toEqual(
      BLOCK_SPECS.map((spec) => [spec.kind, FIGURE_BY_CATEGORY[spec.category]]),
    );
  });
});

describe('shapeSize', () => {
  it('desenha os eventos do mesmo tamanho', () => {
    for (const kind of ['start', 'timer', 'end', 'exception'] as const) {
      expect(shapeSize(nodeOf(kind))).toEqual({
        width: EVENT_SIZE,
        height: EVENT_SIZE,
      });
    }
  });

  it('dá à atividade a caixa nominal como tamanho mínimo', () => {
    expect(shapeSize(nodeOf('task'))).toEqual(BLOCK_SIZE);
  });

  it.each([
    [0, GATEWAY_SIZE],
    [2, GATEWAY_SIZE],
    [3, GATEWAY_SIZE],
    [4, 64],
    [6, 96],
  ])('faz o losango de %i saídas com a diagonal de %i', (count, size) => {
    expect(shapeSize(splitWith(count))).toEqual({ width: size, height: size });
  });
});

describe('shapeBox', () => {
  it.each(ALL_KINDS)('mantém o centro de %s onde ele foi gravado', (kind) => {
    const node = nodeOf(kind);
    const box: Box = { x: 240, y: 96, ...nominalSize(node) };

    expect(centerOf(shapeBox({ node, box }))).toEqual(centerOf(box));
  });

  it('usa a caixa de 180 por 64 em todo bloco que não fica preso a outro', () => {
    for (const kind of ALL_KINDS) {
      const expected =
        kind === 'exception' ? { width: 40, height: 40 } : BLOCK_SIZE;

      expect(nominalSize(nodeOf(kind))).toEqual(expected);
    }
  });

  it('mantém o centro do losango que cresceu além da altura da caixa', () => {
    const box: Box = { x: 0, y: 0, ...BLOCK_SIZE };

    expect(shapeBox({ node: splitWith(6), box })).toEqual({
      x: 42,
      y: -16,
      width: 96,
      height: 96,
    });
  });

  it('acompanha a atividade que cresceu com o texto', () => {
    const box: Box = { x: 10, y: 20, width: 240, height: 120 };

    expect(shapeBox({ node: nodeOf('task'), box })).toBe(box);
  });
});

describe('placedOutputs', () => {
  it('guarda a ordem e os ids das saídas', () => {
    const outputs = placedOutputs(
      nodeOf('approval', { dueIn: { amount: 1, unit: 'days' } }),
    );

    expect(outputs.map((output) => output.port.id)).toEqual([
      'approved',
      'rejected',
      'expired',
    ]);
  });

  it('põe as duas saídas do desvio no meio dos lados de baixo do losango', () => {
    expect(placesOf(splitWith(2))).toEqual([
      { x: 0.25, y: 0.75, nameSide: 'left' },
      { x: 0.75, y: 0.75, nameSide: 'right' },
    ]);
  });

  it('põe a saída do meio no vértice de baixo do losango, com o nome embaixo', () => {
    const [, middle] = placesOf(splitWith(3));

    expect(middle).toEqual({ x: 0.5, y: 1, nameSide: 'below' });
  });

  it('distribui as saídas da atividade na borda de baixo', () => {
    expect(placesOf(nodeOf('approval'))).toEqual([
      { x: 0.25, y: 1, nameSide: 'below' },
      { x: 0.75, y: 1, nameSide: 'below' },
    ]);
  });

  it('põe as saídas do evento sobre a circunferência', () => {
    const places = placesOf(
      nodeOf('wait-event', { deadline: { amount: 48, unit: 'hours' } }),
    );

    expect(places.map((place) => place.nameSide)).toEqual<NameSide[]>([
      'left',
      'right',
    ]);
    for (const { x, y } of places) {
      expect(Math.hypot(x - 0.5, y - 0.5)).toBeCloseTo(0.5, 6);
      expect(y).toBeGreaterThan(0.5);
    }
  });

  it('não tem lugar nenhum no bloco sem saída', () => {
    expect(placedOutputs(nodeOf('end'))).toEqual([]);
  });
});
