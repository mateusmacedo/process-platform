import type { StepField } from '@/shared/process/fields';

import { stepFieldProblems } from './validation-step-fields';

const amount: StepField = {
  id: 'amount',
  label: 'Valor',
  type: 'number',
  required: true,
};

describe('stepFieldProblems', () => {
  it('não acha problema em campo com nome próprio e lista com opção', () => {
    const origin: StepField = {
      id: 'origin',
      label: 'Origem',
      type: 'choice',
      required: false,
      options: ['', 'Loja'],
    };

    expect(stepFieldProblems([amount, origin])).toEqual([
      { field: amount, position: 1, name: null, lacksOptions: false },
      { field: origin, position: 2, name: null, lacksOptions: false },
    ]);
  });

  it('marca o nome em branco e o que repete um campo anterior', () => {
    const blank: StepField = { ...amount, id: 'blank', label: '  ' };
    const again: StepField = { ...amount, id: 'again', label: ' VALOR ' };
    const otherBlank: StepField = { ...amount, id: 'other', label: '' };

    const problems = stepFieldProblems([amount, blank, again, otherBlank]);

    expect(problems.map((problem) => problem.name)).toEqual([
      null,
      'blank',
      'repeated',
      'blank',
    ]);
  });

  it('marca a lista sem nenhuma opção escrita', () => {
    const none: StepField = { ...amount, id: 'none', type: 'choice' };
    const blanks: StepField = { ...none, id: 'blanks', options: [' ', ''] };

    const problems = stepFieldProblems([none, blanks]);

    expect(problems.map((problem) => problem.lacksOptions)).toEqual([
      true,
      true,
    ]);
  });
});
