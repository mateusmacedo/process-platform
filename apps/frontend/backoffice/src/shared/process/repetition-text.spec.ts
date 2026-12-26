import {
  type RepetitionEnd,
  repetitionEndText,
  repetitionProblemText,
  repetitionStartText,
} from './repetition-text';

function ended(changes: Partial<RepetitionEnd>): RepetitionEnd {
  return {
    ending: 'all_instances',
    created: 3,
    completed: 3,
    terminated: 0,
    ...changes,
  };
}

describe('repetitionStartText', () => {
  it('diz quantas instâncias a etapa abre e como', () => {
    expect(repetitionStartText({ mode: 'parallel', instances: 3 })).toBe(
      'abre 3 instâncias ao mesmo tempo',
    );
    expect(repetitionStartText({ mode: 'sequential', instances: 3 })).toBe(
      'abre 3 instâncias, uma de cada vez',
    );
  });

  it('não diz o modo de uma instância só', () => {
    expect(repetitionStartText({ mode: 'parallel', instances: 1 })).toBe(
      'abre 1 instância',
    );
  });

  it('diz que o processo segue quando não há instância', () => {
    expect(repetitionStartText({ mode: 'parallel', instances: 0 })).toBe(
      'nenhuma instância para abrir, e o processo segue',
    );
  });
});

describe('repetitionEndText', () => {
  it('diz quantas instâncias concluíram', () => {
    expect(repetitionEndText(ended({}))).toBe(
      'todas as instâncias terminaram: 3 concluídas',
    );
  });

  it('chama de dispensada a instância que a condição de conclusão retirou', () => {
    const end = ended({
      ending: 'completion_condition',
      completed: 2,
      terminated: 1,
    });

    expect(repetitionEndText(end)).toBe(
      'a condição de conclusão encerrou a etapa: 2 concluídas e 1 dispensada',
    );
  });

  it.each([
    ['interrupted', 'a etapa foi interrompida: 1 concluída e 2 retiradas'],
    ['path_ended', 'o caminho da etapa terminou: 1 concluída e 2 retiradas'],
    ['other', 'a repetição terminou: 1 concluída e 2 retiradas'],
  ])('chama de retirada a instância que saiu por %s', (ending, text) => {
    const end = ended({ ending, completed: 1, terminated: 2 });

    expect(repetitionEndText(end)).toBe(text);
  });

  it('diz que nenhuma instância abriu', () => {
    const end = ended({ created: 0, completed: 0 });

    expect(repetitionEndText(end)).toBe(
      'todas as instâncias terminaram: nenhuma instância aberta',
    );
  });
});

describe('repetitionProblemText', () => {
  it('diz que a condição valeu como falsa, com o motivo quando ele veio', () => {
    expect(repetitionProblemText('divisão por zero')).toBe(
      'a condição de conclusão não se calculou e valeu como falsa: divisão por zero',
    );
    expect(repetitionProblemText('')).toBe(
      'a condição de conclusão não se calculou e valeu como falsa',
    );
  });
});
