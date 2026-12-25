import {
  type Area,
  entryInto,
  overlaps,
  passesThrough,
  segmentsOf,
} from './line-area';

const area: Area = { left: 0, top: 0, right: 100, bottom: 100 };

describe('line-area', () => {
  it('divide a linha nos trechos entre os pontos', () => {
    const [first, corner, last] = [
      { x: 0, y: 0 },
      { x: 0, y: 50 },
      { x: 80, y: 50 },
    ];

    expect(segmentsOf([first, corner, last])).toEqual([
      { from: first, to: corner },
      { from: corner, to: last },
    ]);
    expect(segmentsOf([first])).toEqual([]);
  });

  it('diz em que parte do trecho ele entra na área, nos dois sentidos', () => {
    const down = { from: { x: 50, y: -100 }, to: { x: 50, y: 100 } };
    const up = { from: { x: 50, y: 200 }, to: { x: 50, y: 0 } };

    expect(entryInto({ segment: down, area })).toBe(0.5);
    expect(entryInto({ segment: up, area })).toBe(0.5);
  });

  it('entra no começo quando o trecho já começa dentro', () => {
    const segment = { from: { x: 10, y: 10 }, to: { x: 300, y: 10 } };

    expect(entryInto({ segment, area })).toBe(0);
  });

  it('deixa fora o trecho que passa ao lado, na frente ou só na diagonal', () => {
    const beside = { from: { x: 150, y: 0 }, to: { x: 150, y: 100 } };
    const ahead = { from: { x: 50, y: 150 }, to: { x: 50, y: 300 } };
    const corner = { from: { x: 90, y: -50 }, to: { x: 160, y: 20 } };

    for (const segment of [beside, ahead, corner]) {
      expect(entryInto({ segment, area })).toBeUndefined();
    }
  });

  it('põe a linha que corre em cima da borda numa das duas áreas só', () => {
    const next: Area = { ...area, left: 100, right: 200 };
    const points = [
      { x: 100, y: 10 },
      { x: 100, y: 90 },
    ];

    expect(passesThrough({ points, area })).toBe(false);
    expect(passesThrough({ points, area: next })).toBe(true);
  });

  it('diz se duas áreas dividem um pedaço do desenho', () => {
    const inside: Area = { left: 90, top: 90, right: 120, bottom: 120 };
    const touching: Area = { left: 100, top: 0, right: 200, bottom: 100 };
    const below: Area = { left: 0, top: 130, right: 100, bottom: 200 };

    expect(overlaps({ area, other: inside })).toBe(true);
    expect(overlaps({ area, other: touching })).toBe(false);
    expect(overlaps({ area, other: below })).toBe(false);
  });
});
