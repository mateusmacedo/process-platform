import { fakeTask } from '@/shared/api/task-api-fake';
import { PURCHASE_DATA } from '@/shared/api/task-brief-test-kit';

import { fieldSourcesOf } from './field-source';

const TASK = fakeTask({
  stepName: 'Justificar compra',
  instructions: 'Explique por que a compra é necessária.',
  expectedResult: 'Um motivo com o nome de quem vai usar.',
  description: 'Compra de equipamento da analista nova.',
  processData: PURCHASE_DATA,
});

const CARD = {
  title: 'Compra de notebook',
  description: 'A nova analista começa na segunda.',
  fields: [{ label: 'Centro de custo', value: 'Tecnologia' }],
};

const NOT_FOUND = ['Fonte não localizada'];

function sourcesOf(excerpt: string): readonly string[] {
  return fieldSourcesOf({ excerpt, task: TASK, card: CARD });
}

describe('fonte de um trecho usado', () => {
  it.each([
    ['o nome da etapa', 'Justificar compra'],
    ['as instruções', 'por que a compra é necessária'],
    ['o resultado esperado', 'nome de quem vai usar'],
    ['a descrição', 'equipamento da analista nova'],
  ])('localiza na tarefa: %s', (_name, excerpt) => {
    expect(sourcesOf(excerpt)).toEqual(['Tarefa']);
  });

  it('localiza nos dados do processo, com o rótulo do campo', () => {
    expect(sourcesOf('Urgente')).toEqual(['Dados do processo: Observação']);
  });

  it.each([
    ['Compra de notebook', 'Cartão: Título'],
    ['começa na segunda', 'Cartão: Descrição'],
    ['Tecnologia', 'Cartão: Centro de custo'],
  ])('localiza no cartão: %s', (excerpt, label) => {
    expect(sourcesOf(excerpt)).toEqual([label]);
  });

  it('com o mesmo trecho em duas fontes, mostra as duas', () => {
    expect(sourcesOf('analista')).toEqual(['Tarefa', 'Cartão: Descrição']);
  });

  it('não adivinha a fonte do trecho que não se localiza', () => {
    expect(sourcesOf('trecho que ninguém escreveu')).toEqual(NOT_FOUND);
  });

  it('sem o cartão lido, o trecho que só está nele fica sem fonte', () => {
    const excerpt = 'começa na segunda';

    expect(fieldSourcesOf({ excerpt, task: TASK })).toEqual(NOT_FOUND);
  });
});
