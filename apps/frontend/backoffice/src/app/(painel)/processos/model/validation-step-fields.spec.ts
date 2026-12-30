import type { StepField } from '@/shared/process/fields';

import { isIncomplete, stepFieldProblems } from './validation-step-fields';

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
      {
        field: amount,
        position: 1,
        name: null,
        lacksOptions: false,
        lacksFileTypes: false,
        badFileSize: false,
      },
      {
        field: origin,
        position: 2,
        name: null,
        lacksOptions: false,
        lacksFileTypes: false,
        badFileSize: false,
      },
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

describe('problemas de um grupo', () => {
  function group(fields: readonly StepField[]): StepField {
    return { id: 'g', label: 'Sócios', type: 'group', required: false, fields };
  }

  function text(id: string, label: string): StepField {
    return { id, label, type: 'text', required: false };
  }

  it('aponta o grupo sem subcampos e o que passa do teto', () => {
    const many = Array.from({ length: 11 }, (_, index) =>
      text(`f${index}`, `Campo ${index}`),
    );

    const [empty] = stepFieldProblems([group([])]);
    const [full] = stepFieldProblems([group(many)]);

    expect(empty.group?.size).toBe('empty');
    expect(full.group?.size).toBe('too-many');
    expect(isIncomplete(empty)).toBe(true);
  });

  it('aponta nome em branco ou repetido, opções que faltam e tipo recusado', () => {
    const [problems] = stepFieldProblems([
      group([
        text('a', ''),
        text('b', 'Nome'),
        text('c', 'Nome'),
        { id: 'd', label: 'Perfil', type: 'choice', required: false },
        { id: 'e', label: 'Itens', type: 'group', required: false },
      ]),
    ]);

    expect(
      problems.group?.subfields.map(({ name, lacksOptions, unsupported }) => [
        name,
        lacksOptions,
        unsupported,
      ]),
    ).toEqual([
      ['blank', false, false],
      [null, false, false],
      ['repeated', false, false],
      [null, true, false],
      [null, false, true],
    ]);
  });

  it('o grupo completo não tem o que corrigir', () => {
    const [problems] = stepFieldProblems([group([text('a', 'Nome')])]);

    expect(isIncomplete(problems)).toBe(false);
  });
});
