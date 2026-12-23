import { filledValues, noteOf, withoutHidden } from './simulation-answers';

describe('filledValues', () => {
  it('deixa de fora o texto apagado e mantém a marca da caixa, desmarcada ou não', () => {
    expect(
      filledValues({ nome: 'Ana', obs: '', aceito: false, urgente: true }),
    ).toEqual({ nome: 'Ana', aceito: false, urgente: true });
  });

  it('devolve vazio quando nada foi preenchido', () => {
    expect(filledValues({})).toEqual({});
  });

  it('manda a lista de valores sem as linhas em branco, e deixa de fora a que ficou sem linha', () => {
    expect(filledValues({ itens: [' 1 ', '', '2'], datas: ['', ' '] })).toEqual(
      { itens: ['1', '2'] },
    );
  });
});

describe('noteOf', () => {
  it('apara os espaços da observação', () => {
    expect(noteOf('  ok  ')).toBe('ok');
  });

  it('não manda a observação vazia ou só com espaços', () => {
    expect(noteOf('')).toBeUndefined();
    expect(noteOf('   ')).toBeUndefined();
  });
});

describe('withoutHidden', () => {
  const fields = [
    { id: 'a', label: 'A', type: 'text' as const, required: false },
    { id: 'b', label: 'B', type: 'text' as const, required: false },
  ];

  it('tira só os valores dos campos que não aparecem', () => {
    expect(
      withoutHidden({
        values: { a: '1', b: '2', outro: '3' },
        fields,
        visible: [fields[0]],
      }),
    ).toEqual({ a: '1', outro: '3' });
  });
});
