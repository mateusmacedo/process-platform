import {
  DEFAULT_FORMAT,
  drawingSize,
  HEADER_HEIGHT,
  pageRule,
  sheetSize,
} from './print-paper';

describe('print-paper', () => {
  it('dá a área impressa do A4, sem as margens e sem passar do papel', () => {
    expect(sheetSize({ paper: 'a4', orientation: 'portrait' })).toEqual({
      width: 718,
      height: 1046,
    });
  });

  it('troca os lados na paisagem', () => {
    expect(sheetSize({ paper: 'a4', orientation: 'landscape' })).toEqual({
      width: 1046,
      height: 718,
    });
  });

  it('cabe o dobro do desenho de cada lado na metade da escala', () => {
    const whole = drawingSize(DEFAULT_FORMAT);
    const half = drawingSize({ ...DEFAULT_FORMAT, scalePercent: 50 });

    expect(whole).toEqual({ width: 718, height: 1046 - HEADER_HEIGHT });
    expect(half).toEqual({ width: whole.width * 2, height: whole.height * 2 });
  });

  it('escreve a regra da página com o papel e a orientação', () => {
    expect(
      pageRule({ paper: 'letter', orientation: 'landscape', scalePercent: 75 }),
    ).toBe('@page { size: letter landscape; margin: 10mm; }');
  });
});
