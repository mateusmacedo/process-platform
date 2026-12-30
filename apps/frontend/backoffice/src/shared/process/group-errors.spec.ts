import { readGroupErrors } from './group-errors';

const BASE = {
  groupId: 'g',
  groupLabel: 'Sócios',
  subfields: [{ id: 's1', label: 'CNPJ' }],
  sentRows: [0, 2, 3],
};

describe('readGroupErrors', () => {
  it('aponta a linha da tela, e não a enviada, na ordem das linhas', () => {
    const errors = readGroupErrors({
      ...BASE,
      refused: [
        { name: 'g/3/s1', message: 'CNPJ não encontrado.' },
        { name: 'g/2/s1', message: 'CNPJ inativo.' },
      ],
    });

    expect(errors.list.map((one) => one.text)).toEqual([
      'Sócios, linha 3, CNPJ: CNPJ inativo.',
      'Sócios, linha 4, CNPJ: CNPJ não encontrado.',
    ]);
    expect(errors.cells.get(2)).toEqual({ s1: 'CNPJ inativo.' });
    expect(errors.cells.get(3)).toEqual({ s1: 'CNPJ não encontrado.' });
  });

  it('guarda a recusa da linha inteira sem subcampo', () => {
    const errors = readGroupErrors({
      ...BASE,
      refused: [{ name: 'g/1', message: 'Linha repetida.' }],
    });

    expect(errors.rows.get(0)).toBe('Linha repetida.');
    expect(errors.list).toEqual([
      {
        name: 'g/1',
        position: 0,
        fieldId: '',
        text: 'Sócios, linha 1: Linha repetida.',
      },
    ]);
  });

  it('ignora o outro grupo, o campo do topo e a linha que não foi enviada', () => {
    const errors = readGroupErrors({
      ...BASE,
      refused: [
        { name: 'h/1/s1', message: 'x' },
        { name: 'g/4/s1', message: 'x' },
        { name: 'g', message: 'x' },
      ],
    });

    expect(errors.list).toEqual([]);
  });
});
