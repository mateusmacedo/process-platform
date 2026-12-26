import { toStepInstance } from './step-instance-contract';

const SECOND = { mode: 'parallel', loopCounter: 2, instancesToGenerate: 3 };

describe('toStepInstance', () => {
  it('lê o modo, o número e o total da instância', () => {
    expect(toStepInstance(SECOND)).toEqual({
      mode: 'parallel',
      number: 2,
      total: 3,
    });
  });

  it.each([
    ['um texto', 'Fornecedor B'],
    ['um número', 2.5],
    ['a linha de um grupo', { nome: 'Gráfica Sul', urgente: true }],
  ])('lê o item que é %s', (_name, item) => {
    expect(toStepInstance({ ...SECOND, item })?.item).toEqual(item);
  });

  it('deixa de fora da linha o subcampo em branco', () => {
    const item = { nome: 'Gráfica Sul', prazo: null };

    expect(toStepInstance({ ...SECOND, item })?.item).toEqual({
      nome: 'Gráfica Sul',
    });
  });

  it.each([
    ['uma lista', ['a', 'b']],
    ['nulo', null],
    ['uma linha sem valor nenhum', { nome: null }],
  ])('mantém a instância e tira só o item que é %s', (_name, item) => {
    expect(toStepInstance({ ...SECOND, item })).toEqual({
      mode: 'parallel',
      number: 2,
      total: 3,
    });
  });

  it.each([
    ['a etapa que não se repete', null],
    ['a etapa sem o campo', undefined],
    ['o modo que o painel não conhece', { ...SECOND, mode: 'outro' }],
    ['o número antes do primeiro', { ...SECOND, loopCounter: 0 }],
    ['o total em texto', { ...SECOND, instancesToGenerate: '3' }],
  ])('não devolve instância: %s', (_name, value) => {
    expect(toStepInstance(value)).toBeUndefined();
  });
});
