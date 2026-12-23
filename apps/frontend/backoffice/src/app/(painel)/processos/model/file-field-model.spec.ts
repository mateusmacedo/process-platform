import type { StepField } from '@/shared/process/fields';

import { comparisonsFor } from './field-visibility-rule';
import { readStepFields } from './step-field-reading';
import { isIncomplete, stepFieldProblems } from './validation-step-fields';

const field: StepField = {
  id: 'a1',
  label: 'Contrato',
  type: 'file',
  required: false,
  file: { types: ['pdf'], maxBytes: 1024 },
};

describe('campo de arquivo no rascunho', () => {
  it('lê o que está pela metade sem valor inicial', () => {
    const [half, none] = readStepFields([
      { ...field, initial: "'x'", file: { types: ['exe'], maxBytes: 0 } },
      { ...field, id: 'a2', file: undefined },
    ]);

    expect(half).toMatchObject({ file: { types: [], maxBytes: 0 } });
    expect(half?.initial).toBeUndefined();
    expect(none).toMatchObject({ file: { types: [], maxBytes: 512000 } });
  });

  it.each([
    [{ types: [], maxBytes: 10 }, true, false],
    [{ types: ['pdf'], maxBytes: 0 }, false, true],
    [{ types: ['pdf'], maxBytes: 512001 }, false, true],
    [{ types: ['pdf'], maxBytes: 512000 }, false, false],
  ] as const)('aponta o que falta em %j', (file, noTypes, badSize) => {
    const [problems] = stepFieldProblems([{ ...field, file }]);

    expect(problems).toMatchObject({
      lacksFileTypes: noTypes,
      badFileSize: badSize,
    });
    expect(problems && isIncomplete(problems)).toBe(noTypes || badSize);
  });
});

describe('campo de arquivo na regra de exibição', () => {
  it('só compara se foi preenchido', () => {
    expect(comparisonsFor('file').map(({ value }) => value)).toEqual([
      'filled',
      'empty',
    ]);
  });
});
