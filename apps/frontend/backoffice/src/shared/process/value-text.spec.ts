import { rowText, storedText, type ValueShape } from './value-text';

const NO_MEMBERS: ValueShape['members'] = new Map();

const named = (label: string): ValueShape => ({
  label,
  date: false,
  members: NO_MEMBERS,
});

const DATE: ValueShape = { ...named('Desde'), date: true };

const CUSTOMER: ValueShape = {
  ...named('Cliente'),
  members: new Map([
    ['nome', named('Nome')],
    ['desde', DATE],
    ['cidade', named('Cidade')],
  ]),
};

describe('storedText', () => {
  it.each([
    ['Ana', 'Ana'],
    [2.5, '2.5'],
    [0, '0'],
    [true, 'Sim'],
    [false, 'Não'],
    [null, '—'],
    [undefined, '—'],
    [['site', 'loja'], 'site, loja'],
    [[true, null], 'Sim, —'],
    [[], ''],
    [{}, '—'],
  ])('escreve o valor simples e a lista: %j', (value, text) => {
    expect(storedText({ value })).toBe(text);
  });

  it('escreve a data no formato do calendário, e a que não existe como veio', () => {
    expect(storedText({ value: '2026-12-25', shape: DATE })).toBe('25/12/2026');
    expect(
      storedText({ value: ['2026-12-25', '2026-02-31'], shape: DATE }),
    ).toBe('25/12/2026, 2026-02-31');
  });

  it('escreve o objeto pelos nomes e na ordem que a tela conhece, com o resto no fim', () => {
    const value = {
      extra: 1,
      cidade: 'Recife',
      desde: '2024-03-01',
      nome: 'Ana',
    };

    expect(storedText({ value, shape: CUSTOMER })).toBe(
      'Nome: Ana; Desde: 01/03/2024; Cidade: Recife; extra: 1',
    );
  });

  it('sem nada sobre o valor, usa a chave de cada campo', () => {
    const value = { nome: 'Ana', cidade: 'Recife' };

    expect(storedText({ value })).toBe('nome: Ana; cidade: Recife');
    expect(storedText({ value, shape: named('Cliente') })).toBe(
      'nome: Ana; cidade: Recife',
    );
  });

  it('escreve a lista de objetos com uma linha por item', () => {
    const value = [{ nome: 'Ana', cidade: 'Recife' }, { nome: 'Bia' }];

    expect(storedText({ value, shape: CUSTOMER })).toBe(
      'Linha 1: Nome: Ana, Cidade: Recife\nLinha 2: Nome: Bia',
    );
  });

  it('põe entre parênteses o objeto e os itens de dentro de outro', () => {
    const value = {
      cliente: { nome: 'Ana', endereco: { cidade: 'Recife' } },
      canais: ['site', 'loja'],
      itens: [{ produto: 'Caixa', quantidade: 2 }, { produto: 'Fita' }],
    };

    expect(storedText({ value })).toBe(
      'cliente: (nome: Ana; endereco: (cidade: Recife)); canais: site, loja; itens: (produto: Caixa, quantidade: 2), (produto: Fita)',
    );
  });

  it('separa por ponto e vírgula os campos da linha que tem uma lista dentro', () => {
    const value = [{ produto: 'Caixa', etiquetas: ['a', 'b'] }, 'solto'];

    expect(storedText({ value })).toBe(
      'Linha 1: produto: Caixa; etiquetas: a, b\nLinha 2: solto',
    );
  });

  it('mostra o arquivo pelo nome, e não campo a campo', () => {
    const value = {
      fileId: 'f-1',
      taskId: 'r.t',
      name: 'nota.pdf',
      mediaType: 'application/pdf',
      size: 10,
    };

    expect(storedText({ value })).toBe('nota.pdf');
    expect(storedText({ value: [value, null] })).toBe('nota.pdf, —');
  });
});

describe('rowText', () => {
  it('escreve a linha de um grupo separada por vírgula', () => {
    expect(rowText({ value: { nome: 'Ana', assina: true } })).toBe(
      'nome: Ana, assina: Sim',
    );
  });
});
