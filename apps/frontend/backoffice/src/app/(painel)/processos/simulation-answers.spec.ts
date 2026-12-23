import {
  filledValues,
  groupsProblem,
  noteOf,
  withoutHidden,
} from './simulation-answers';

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

describe('filledValues: grupo', () => {
  it('manda as linhas sem os textos apagados e sem a linha em que nada foi preenchido', () => {
    expect(
      filledValues({
        socios: [{ s1: 'Ana', s2: '' }, { s1: '', s3: false }, { s3: true }],
        vazio: [{}],
      }),
    ).toEqual({ socios: [{ s1: 'Ana' }, { s3: true }] });
  });
});

describe('groupsProblem', () => {
  const name = {
    id: 's1',
    label: 'Nome',
    type: 'text' as const,
    required: true,
  };
  const fields = [
    { id: 'obs', label: 'Obs', type: 'text' as const, required: true },
    {
      id: 'g',
      label: 'Sócios',
      type: 'group' as const,
      required: false,
      fields: [name, { ...name, id: 's2', label: 'Cota', required: false }],
    },
  ];

  it('aponta a linha pela posição na tela, contando a em branco', () => {
    expect(groupsProblem({ fields, values: { g: [{}, { s2: '10' }] } })).toBe(
      'Preencha: Sócios, linha 2: Nome.',
    );
  });

  it('deixa os campos simples para o servidor', () => {
    expect(
      groupsProblem({ fields, values: { g: [{ s1: 'Ana' }] } }),
    ).toBeUndefined();
  });
});

describe('filledValues: arquivo', () => {
  it('mantém a referência e tira o arquivo removido', () => {
    const file = {
      fileId: 'f-1',
      taskId: 'r.t',
      name: 'a.pdf',
      mediaType: 'application/pdf',
      size: 1,
    };

    expect(filledValues({ a: file, b: '' })).toEqual({ a: file });
  });
});
