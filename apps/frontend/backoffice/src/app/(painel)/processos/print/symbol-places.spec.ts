import type { Area } from './line-area';
import type { PageBreak, SheetSide } from './page-breaks';
import { placeSymbols } from './symbol-places';

const area: Area = { left: 100, top: 1000, right: 700, bottom: 1500 };

interface BreakAtParams {
  readonly letter?: string;
  readonly side: SheetSide;
  readonly x?: number;
  readonly y?: number;
}

function breakAt({
  letter = 'A',
  side,
  x = 400,
  y = 1200,
}: BreakAtParams): PageBreak {
  return {
    edgeId: 'e',
    letter,
    direction: 'out',
    sheet: 1,
    otherSheet: 2,
    side,
    point: { x, y },
  };
}

interface PlacesParams {
  readonly breaks: readonly PageBreak[];
  readonly scale?: number;
}

function places({ breaks, scale = 1 }: PlacesParams) {
  return placeSymbols({ breaks, area, scale }).map(({ letter, x, y }) => ({
    letter,
    x,
    y,
  }));
}

describe('placeSymbols', () => {
  it('põe o símbolo em cima da linha, por dentro da borda de cada lado', () => {
    const breaks = [
      breakAt({ letter: 'A', side: 'top' }),
      breakAt({ letter: 'B', side: 'right' }),
      breakAt({ letter: 'C', side: 'bottom' }),
      breakAt({ letter: 'D', side: 'left' }),
    ];

    expect(places({ breaks })).toEqual([
      { letter: 'A', x: 300, y: 12 },
      { letter: 'B', x: 582, y: 200 },
      { letter: 'C', x: 300, y: 488 },
      { letter: 'D', x: 18, y: 200 },
    ]);
  });

  it('acompanha a escala do desenho sem encolher o símbolo', () => {
    const breaks = [breakAt({ side: 'bottom' })];

    expect(places({ breaks, scale: 0.5 })).toEqual([
      { letter: 'A', x: 150, y: 238 },
    ]);
  });

  it('afasta as ligações que passam pelo mesmo ponto da borda', () => {
    const breaks = [
      breakAt({ letter: 'A', side: 'bottom' }),
      breakAt({ letter: 'B', side: 'bottom' }),
      breakAt({ letter: 'C', side: 'bottom', x: 200 }),
    ];

    expect(places({ breaks })).toEqual([
      { letter: 'C', x: 100, y: 488 },
      { letter: 'A', x: 300, y: 488 },
      { letter: 'B', x: 384, y: 488 },
    ]);
  });

  it('volta para trás quando não sobra borda à frente', () => {
    const breaks = [
      breakAt({ letter: 'A', side: 'bottom', x: 690 }),
      breakAt({ letter: 'B', side: 'bottom', x: 695 }),
      breakAt({ letter: 'C', side: 'left', y: 1001 }),
      breakAt({ letter: 'D', side: 'left', y: 1002 }),
    ];

    expect(places({ breaks })).toEqual([
      { letter: 'A', x: 476, y: 488 },
      { letter: 'B', x: 560, y: 488 },
      { letter: 'C', x: 18, y: 18 },
      { letter: 'D', x: 18, y: 58 },
    ]);
  });
});
