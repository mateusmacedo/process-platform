import {
  calendarDate,
  filledLines,
  MAX_LIST_ITEMS,
  readItem,
  readListLines,
} from './item-values';

describe('calendarDate', () => {
  it('lê a data AAAA-MM-DD do calendário em DD/MM/AAAA, e recusa a que não existe', () => {
    expect(calendarDate('2026-12-12')).toBe('12/12/2026');
    expect(calendarDate('2026-02-30')).toBeUndefined();
    expect(calendarDate('12/12/2026')).toBeUndefined();
  });
});

describe('readItem', () => {
  it('lê o número finito, a data e o texto, como o campo simples', () => {
    expect(readItem({ type: 'number', text: '2.5' })).toEqual({
      text: '2.5',
      data: 2.5,
    });
    expect(readItem({ type: 'date', text: '2026-01-31' })).toEqual({
      text: '31/01/2026',
      data: '2026-01-31',
    });
    expect(readItem({ type: 'text', text: 'Papel' })).toEqual({
      text: 'Papel',
      data: 'Papel',
    });
  });

  it('recusa o texto fora do tipo', () => {
    expect(readItem({ type: 'number', text: 'muito' })).toBeUndefined();
    expect(readItem({ type: 'date', text: '2026-13-01' })).toBeUndefined();
  });
});

describe('readListLines', () => {
  it('lê os itens na ordem, sem as linhas em branco, e junta o texto com vírgula', () => {
    const reading = readListLines({
      itemType: 'number',
      lines: [' 10 ', '', '2.5', '   '],
    });

    expect(reading).toEqual({
      state: 'filled',
      text: '10, 2.5',
      data: [10, 2.5],
    });
  });

  it('mostra a data dos itens em DD/MM/AAAA e a guarda como AAAA-MM-DD', () => {
    const reading = readListLines({
      itemType: 'date',
      lines: ['2026-12-01', '2026-12-24'],
    });

    expect(reading).toEqual({
      state: 'filled',
      text: '01/12/2026, 24/12/2026',
      data: ['2026-12-01', '2026-12-24'],
    });
  });

  it('fica vazia sem nenhuma linha preenchida', () => {
    expect(readListLines({ itemType: 'text', lines: ['', ' '] })).toEqual({
      state: 'empty',
    });
    expect(readListLines({ itemType: 'text', lines: [] }).state).toBe('empty');
  });

  it('recusa a lista inteira com um item fora do tipo ou com itens demais', () => {
    const many = Array.from({ length: MAX_LIST_ITEMS + 1 }, (_, n) => `${n}`);

    expect(
      readListLines({ itemType: 'number', lines: ['1', 'dois'] }).state,
    ).toBe('invalid');
    expect(readListLines({ itemType: 'number', lines: many }).state).toBe(
      'invalid',
    );
    expect(
      readListLines({ itemType: 'number', lines: many.slice(1) }).state,
    ).toBe('filled');
  });
});

describe('filledLines', () => {
  it('apara as linhas e tira as em branco', () => {
    expect(filledLines([' a ', '', 'b', '  '])).toEqual(['a', 'b']);
  });
});
