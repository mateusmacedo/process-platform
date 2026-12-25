import type { Area } from './line-area';
import {
  type BlockArea,
  type LevelGeometry,
  laneAreas,
  levelAreas,
  levelBounds,
  sheetsOf,
} from './print-pages';
import { DEFAULT_FORMAT, drawingSize } from './print-paper';

const { width: SHEET_WIDTH, height: SHEET_HEIGHT } =
  drawingSize(DEFAULT_FORMAT);

interface BlockAtParams {
  readonly id: string;
  readonly left?: number;
  readonly top: number;
  readonly height?: number;
}

/** Um bloco com o tamanho comum do canvas. */
function blockAt({ id, left = 0, top, height = 64 }: BlockAtParams): BlockArea {
  return { id, left, top, right: left + 180, bottom: top + height };
}

function geometry(parts: Partial<LevelGeometry>): LevelGeometry {
  return { key: '', blocks: [], texts: [], lines: [], lanes: [], ...parts };
}

interface CutParams {
  readonly area: Area;
  readonly block: BlockArea;
}

/** Diz se o fim da folha passa pelo meio do bloco. */
function cuts({ area, block }: CutParams): boolean {
  return block.top < area.bottom && area.bottom < block.bottom;
}

describe('levelBounds', () => {
  it('junta blocos, textos, raias e ligações, com uma folga em volta', () => {
    const bounds = levelBounds(
      geometry({
        blocks: [blockAt({ id: 'a', top: 0 })],
        texts: [{ left: 170, top: 10, right: 260, bottom: 30 }],
        lines: [
          {
            id: 'e',
            points: [
              { x: 90, y: 64 },
              { x: -40, y: 300 },
            ],
          },
        ],
      }),
    );

    expect(bounds).toEqual({ left: -56, top: -16, right: 276, bottom: 316 });
  });

  it('não tem limites no nível sem blocos, mesmo com raias', () => {
    const lane = { id: 'l', name: 'Compras', left: 0, top: 0 };
    const lanes = [{ ...lane, right: 256, bottom: 100 }];

    expect(levelBounds(geometry({ lanes }))).toBeNull();
    expect(
      sheetsOf({ levels: [geometry({ lanes })], format: DEFAULT_FORMAT }),
    ).toEqual([]);
  });
});

describe('laneAreas', () => {
  it('fecha as raias em volta dos blocos, lado a lado', () => {
    const lanes = [
      { id: 'l1', name: 'Compras', width: 256 },
      { id: 'l2', name: 'Diretoria', width: 300 },
    ];

    expect(
      laneAreas({ lanes, blocks: [blockAt({ id: 'a', top: 16 })] }),
    ).toEqual([
      { id: 'l1', name: 'Compras', left: 0, top: -48, right: 256, bottom: 144 },
      {
        id: 'l2',
        name: 'Diretoria',
        left: 256,
        top: -48,
        right: 556,
        bottom: 144,
      },
    ]);
    expect(laneAreas({ lanes, blocks: [] })).toEqual([]);
  });
});

describe('levelAreas', () => {
  it('deixa numa folha só o que cabe nela', () => {
    const areas = levelAreas({
      geometry: geometry({ blocks: [blockAt({ id: 'a', top: 0 })] }),
      format: DEFAULT_FORMAT,
    });

    expect(areas).toEqual([{ left: -16, top: -16, right: 196, bottom: 80 }]);
  });

  it('corta entre os blocos, com espaço para o símbolo, em vez de partir um deles', () => {
    const middle = blockAt({ id: 'b', top: SHEET_HEIGHT - 48 });
    const blocks = [
      blockAt({ id: 'a', top: 0 }),
      middle,
      blockAt({ id: 'c', top: SHEET_HEIGHT + 400 }),
    ];

    const [first, second] = levelAreas({
      geometry: geometry({ blocks }),
      format: DEFAULT_FORMAT,
    });

    expect(first.bottom).toBe(middle.top - 24);
    expect(second.top).toBe(first.bottom);
  });

  it('não corta um texto entre os blocos', () => {
    const label = { left: 60, top: 990, right: 120, bottom: 1010 };
    const blocks = [
      blockAt({ id: 'a', top: 0 }),
      blockAt({ id: 'b', top: 1400 }),
    ];

    const [first] = levelAreas({
      geometry: geometry({ blocks, texts: [label] }),
      format: DEFAULT_FORMAT,
    });

    expect(first.bottom).toBe(label.top);
  });

  it('abre mão do espaço do símbolo quando os blocos estão colados', () => {
    const blocks = Array.from({ length: 30 }, (_, index) =>
      blockAt({ id: `b${index}`, top: index * 80 }),
    );

    const areas = levelAreas({
      geometry: geometry({ blocks }),
      format: DEFAULT_FORMAT,
    });

    expect(areas.length).toBeGreaterThan(1);
    for (const area of areas) {
      expect(blocks.filter((block) => cuts({ area, block }))).toEqual([]);
    }
  });

  it('parte o bloco maior que a folha, que não tem onde caber inteiro', () => {
    const tall = blockAt({ id: 'a', top: 0, height: SHEET_HEIGHT * 1.5 });

    const [first] = levelAreas({
      geometry: geometry({ blocks: [tall] }),
      format: DEFAULT_FORMAT,
    });

    expect(first.bottom - first.top).toBe(SHEET_HEIGHT);
  });

  it('continua ao lado e embaixo, na ordem de leitura', () => {
    const far = { left: SHEET_WIDTH + 200, top: SHEET_HEIGHT + 200 };
    const areas = levelAreas({
      geometry: geometry({
        blocks: [
          blockAt({ id: 'a', top: 0 }),
          blockAt({ id: 'b', left: far.left, top: 0 }),
          blockAt({ id: 'c', top: far.top }),
          blockAt({ id: 'd', left: far.left, top: far.top }),
        ],
      }),
      format: DEFAULT_FORMAT,
    });

    expect(areas).toHaveLength(4);
    const [first, right, below] = areas;
    expect(right.left).toBe(first.right);
    expect(right.top).toBe(first.top);
    expect(below.left).toBe(first.left);
    expect(below.top).toBe(first.bottom);
  });
});

describe('sheetsOf', () => {
  it('diz o que cai em cada folha e numera em sequência por todos os níveis', () => {
    const tall = geometry({
      key: '',
      blocks: [
        blockAt({ id: 'a', top: 0 }),
        blockAt({ id: 'b', top: SHEET_HEIGHT + 200 }),
      ],
      lines: [
        {
          id: 'a-b',
          points: [
            { x: 90, y: 64 },
            { x: 90, y: SHEET_HEIGHT + 200 },
          ],
        },
      ],
    });
    const inner = geometry({
      key: 'sub',
      blocks: [blockAt({ id: 'c', top: 0 })],
    });

    const sheets = sheetsOf({ levels: [tall, inner], format: DEFAULT_FORMAT });

    expect(
      sheets.map(({ number, levelKey, blockIds, edgeIds }) => ({
        number,
        levelKey,
        blockIds,
        edgeIds,
      })),
    ).toEqual([
      { number: 1, levelKey: '', blockIds: ['a'], edgeIds: ['a-b'] },
      { number: 2, levelKey: '', blockIds: ['b'], edgeIds: ['a-b'] },
      { number: 3, levelKey: 'sub', blockIds: ['c'], edgeIds: [] },
    ]);
  });

  it('não gasta folha com a parte do desenho que não tem nada', () => {
    const blocks = [
      blockAt({ id: 'a', top: 0 }),
      blockAt({ id: 'd', left: SHEET_WIDTH + 200, top: SHEET_HEIGHT + 200 }),
    ];

    const sheets = sheetsOf({
      levels: [geometry({ blocks })],
      format: DEFAULT_FORMAT,
    });

    expect(sheets.map((sheet) => sheet.blockIds)).toEqual([['a'], ['d']]);
  });

  it('mantém a folha que só tem o nome de uma raia', () => {
    const blocks = [blockAt({ id: 'a', top: 0 })];
    const lanes = laneAreas({
      lanes: [
        { id: 'l1', name: 'Compras', width: SHEET_WIDTH },
        { id: 'l2', name: 'Diretoria', width: 256 },
      ],
      blocks,
    });

    const sheets = sheetsOf({
      levels: [geometry({ blocks, lanes })],
      format: DEFAULT_FORMAT,
    });

    expect(sheets.map((sheet) => sheet.blockIds)).toEqual([['a'], []]);
  });
});
