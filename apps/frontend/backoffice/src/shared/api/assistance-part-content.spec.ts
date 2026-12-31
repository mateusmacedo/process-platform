import { toPartContent } from './assistance-contract-readers';

describe('toPartContent', () => {
  it('ignora o item fora do contrato sem derrubar os demais', () => {
    const content = toPartContent({
      operations: [
        null,
        'addStep',
        { type: 'apagarTudo' },
        { type: 'addStep', id: 'n1', options: ['TI', 7], label: 3 },
      ],
      openQuestions: [
        null,
        { question: '' },
        { question: 'Quem aprova?', options: 'Diretoria' },
      ],
    });

    expect(content.operations).toHaveLength(1);
    expect(content.operations[0]).toMatchObject({
      id: 'n1',
      label: '',
      options: ['TI'],
      required: false,
    });
    expect(content.openQuestions).toEqual([
      { question: 'Quem aprova?', options: [], nodeId: '' },
    ]);
  });

  it('devolve listas vazias quando a parte não traz proposta', () => {
    expect(toPartContent({ operations: 'x' })).toEqual({
      operations: [],
      openQuestions: [],
    });
  });
});
