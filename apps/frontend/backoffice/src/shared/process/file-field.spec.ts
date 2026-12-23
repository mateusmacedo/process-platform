import { celFormRules } from './cel-form-rules';
import { parseFields } from './field-parsing';
import { validateValues } from './field-validation';
import type { StepField } from './fields';
import {
  acceptsFile,
  type FileReference,
  isFileReference,
} from './file-reference';
import { visibleFields } from './form-visibility';

const reference: FileReference = {
  fileId: 'f-1',
  taskId: 'r.t-1',
  name: 'contrato.pdf',
  mediaType: 'application/pdf',
  size: 100,
};

const field: StepField = {
  id: 'a1',
  label: 'Contrato',
  type: 'file',
  required: true,
  file: { types: ['pdf'], maxBytes: 1000 },
};

describe('campo de arquivo: leitura', () => {
  it('lê o campo com as regras e sem valor inicial', () => {
    const read = parseFields([
      {
        ...field,
        initial: "'x'",
        file: { types: ['pdf', 'exe'], maxBytes: 100 },
      },
    ]);
    expect(read?.[0]).toMatchObject({
      file: { types: ['pdf'], maxBytes: 100 },
      initial: undefined,
    });
  });

  it.each([
    undefined,
    {},
    { types: [] },
    { types: 'pdf' },
    { types: ['pdf'], maxBytes: 0 },
    { types: ['pdf'], maxBytes: 512001 },
  ])('descarta o campo sem regras que o serviço aceite: %j', (file) => {
    expect(parseFields([{ ...field, file }])).toBeUndefined();
  });

  it('reconhece a referência inteira', () => {
    expect(isFileReference(reference)).toBe(true);
    expect(isFileReference({ ...reference, size: 0 })).toBe(false);
    expect(isFileReference({ ...reference, name: '' })).toBe(false);
    expect(isFileReference('f-1')).toBe(false);
  });

  it('aceita só o tipo e o tamanho do campo', () => {
    const rules = { types: ['pdf'], maxBytes: 100 } as const;
    expect(acceptsFile({ rules, file: reference })).toBe(true);
    expect(acceptsFile({ rules, file: { ...reference, size: 101 } })).toBe(
      false,
    );
    expect(
      acceptsFile({ rules, file: { ...reference, mediaType: 'text/plain' } }),
    ).toBe(false);
  });

  it('confere o valor: referência, vazio e outro tipo', () => {
    const check = (value: unknown) =>
      validateValues({ fields: [field], values: { a1: value as string } });
    expect(check(reference)).toMatchObject({
      ok: true,
      entries: [{ label: 'Contrato', value: 'contrato.pdf' }],
      data: { a1: reference },
    });
    expect(check('')).toMatchObject({ ok: false, missing: ['Contrato'] });
    expect(check('f-1')).toMatchObject({ ok: false, invalid: ['Contrato'] });
  });
});

describe('campo de arquivo na regra de exibição', () => {
  const after = (visibleWhen: string): StepField => ({
    id: 'a2',
    label: 'Depois',
    type: 'text',
    required: false,
    visibleWhen,
  });

  function shown(visibleWhen: string, values: Record<string, FileReference>) {
    const fields = [{ ...field, key: 'contrato' }, after(visibleWhen)];
    return visibleFields({ fields, values, rules: celFormRules }).length === 2;
  }

  it('é preenchido com a referência e vazio sem ela', () => {
    expect(shown('has(formulario.contrato)', { a1: reference })).toBe(true);
    expect(shown('has(formulario.contrato)', {})).toBe(false);
    expect(shown('!has(formulario.contrato)', {})).toBe(true);
  });
});
