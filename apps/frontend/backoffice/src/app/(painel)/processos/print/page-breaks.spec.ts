import type { Area } from './line-area';
import { letterOf, pageBreaks } from './page-breaks';
import {
  type EdgeLine,
  type LevelGeometry,
  type PrintSheet,
  sheetsOf,
} from './print-pages';
import { DEFAULT_FORMAT, drawingSize } from './print-paper';

interface LevelWithParams {
  readonly key?: string;
  readonly lines: readonly EdgeLine[];
}

function levelWith({ key = '', lines }: LevelWithParams): LevelGeometry {
  return { key, blocks: [], texts: [], lines, lanes: [] };
}

interface SheetAtParams {
  readonly number: number;
  readonly area: Area;
  readonly levelKey?: string;
}

function sheetAt({ number, area, levelKey = '' }: SheetAtParams): PrintSheet {
  return { number, levelKey, area, blockIds: [], edgeIds: [] };
}

/** Quatro folhas de 100 por 100: a 1 e a 2 em cima, a 3 e a 4 embaixo. */
const GRID: readonly PrintSheet[] = [
  sheetAt({ number: 1, area: { left: 0, top: 0, right: 100, bottom: 100 } }),
  sheetAt({ number: 2, area: { left: 100, top: 0, right: 200, bottom: 100 } }),
  sheetAt({ number: 3, area: { left: 0, top: 100, right: 100, bottom: 200 } }),
  sheetAt({
    number: 4,
    area: { left: 100, top: 100, right: 200, bottom: 200 },
  }),
];

function breaksOf(points: EdgeLine['points']) {
  return pageBreaks({
    sheets: GRID,
    levels: [levelWith({ lines: [{ id: 'e', points }] })],
  });
}

describe('letterOf', () => {
  it('segue o alfabeto e continua com duas letras', () => {
    expect([0, 1, 25, 26, 27, 52].map(letterOf)).toEqual([
      'A',
      'B',
      'Z',
      'AA',
      'AB',
      'BA',
    ]);
  });
});

describe('pageBreaks', () => {
  it('dá à ligação cortada um par com a mesma letra e o número da outra folha', () => {
    const { height } = drawingSize(DEFAULT_FORMAT);
    const target = height + 200;
    const geometry: LevelGeometry = {
      ...levelWith({
        lines: [
          {
            id: 'a-b',
            points: [
              { x: 90, y: 64 },
              { x: 90, y: target },
            ],
          },
        ],
      }),
      blocks: [
        { id: 'a', left: 0, top: 0, right: 180, bottom: 64 },
        { id: 'b', left: 0, top: target, right: 180, bottom: target + 64 },
      ],
    };
    const sheets = sheetsOf({ levels: [geometry], format: DEFAULT_FORMAT });
    const point = { x: 90, y: expect.closeTo(sheets[0].area.bottom) };

    expect(sheets).toHaveLength(2);
    expect(pageBreaks({ sheets, levels: [geometry] })).toEqual([
      {
        edgeId: 'a-b',
        letter: 'A',
        point,
        direction: 'out',
        side: 'bottom',
        sheet: 1,
        otherSheet: 2,
      },
      {
        edgeId: 'a-b',
        letter: 'A',
        point,
        direction: 'in',
        side: 'top',
        sheet: 2,
        otherSheet: 1,
      },
    ]);
  });

  it('não dá símbolo à ligação que fica numa folha só', () => {
    expect(
      breaksOf([
        { x: 10, y: 10 },
        { x: 10, y: 60 },
        { x: 80, y: 60 },
      ]),
    ).toEqual([]);
  });

  it('acha a borda de cada sentido: para o lado, para cima e para trás', () => {
    const sideOut = breaksOf([
      { x: 50, y: 50 },
      { x: 150, y: 50 },
    ]);
    const sideBack = breaksOf([
      { x: 150, y: 50 },
      { x: 50, y: 50 },
    ]);
    const up = breaksOf([
      { x: 50, y: 150 },
      { x: 50, y: 50 },
    ]);

    expect(sideOut.map(({ side }) => side)).toEqual(['right', 'left']);
    expect(sideBack.map(({ side }) => side)).toEqual(['left', 'right']);
    expect(up.map(({ side }) => side)).toEqual(['top', 'bottom']);
    expect(up[0].point).toEqual({ x: 50, y: 100 });
  });

  it('dá uma letra a cada passagem da ligação que atravessa uma folha do meio', () => {
    const breaks = breaksOf([
      { x: 50, y: 50 },
      { x: 50, y: 150 },
      { x: 150, y: 150 },
    ]);

    expect(
      breaks.map(({ letter, sheet, otherSheet }) => ({
        letter,
        sheet,
        otherSheet,
      })),
    ).toEqual([
      { letter: 'A', sheet: 1, otherSheet: 3 },
      { letter: 'A', sheet: 3, otherSheet: 1 },
      { letter: 'B', sheet: 3, otherSheet: 4 },
      { letter: 'B', sheet: 4, otherSheet: 3 },
    ]);
  });

  it('percebe a passagem quando um trecho acaba bem em cima da borda', () => {
    const breaks = breaksOf([
      { x: 50, y: 50 },
      { x: 50, y: 100 },
      { x: 80, y: 100 },
      { x: 80, y: 150 },
    ]);

    expect(breaks).toHaveLength(2);
    expect(breaks[0].point).toEqual({ x: 50, y: 100 });
  });

  it('não repete a letra entre os níveis nem mistura as folhas deles', () => {
    const inner = [
      sheetAt({ number: 5, levelKey: 'sub', area: GRID[0].area }),
      sheetAt({ number: 6, levelKey: 'sub', area: GRID[2].area }),
    ];
    const points = [
      { x: 50, y: 50 },
      { x: 50, y: 150 },
    ];

    const breaks = pageBreaks({
      sheets: [...GRID, ...inner],
      levels: [
        levelWith({ lines: [{ id: 'e', points }] }),
        levelWith({ key: 'sub', lines: [{ id: 'f', points }] }),
      ],
    });

    expect(breaks.map(({ letter, sheet }) => `${letter}${sheet}`)).toEqual([
      'A1',
      'A3',
      'B5',
      'B6',
    ]);
  });
});
