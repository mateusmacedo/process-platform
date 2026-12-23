import conformance from '@org/contracts/conformance/field-check-cases.json';
import { describe, expect, it } from 'vitest';

import { isCheckPath, toDraftCheck, toFieldCheck } from './field-check';
import { parseFields } from './field-parsing';

const CHECK = {
  connectionId: 'conn-1',
  path: '/cnpj/v1/{valor}',
  message: 'CNPJ não encontrado.',
  whenUnavailable: 'block',
} as const;

describe('isCheckPath', () => {
  it.each(conformance.paths)('decide $path como $valid', ({ path, valid }) => {
    expect(isCheckPath(path)).toBe(valid);
  });
});

describe('toFieldCheck', () => {
  it('lê a conferência completa', () => {
    expect(toFieldCheck(CHECK)).toEqual(CHECK);
  });

  it('usa allow quando a escolha falta ou é desconhecida', () => {
    const read = toFieldCheck({ ...CHECK, whenUnavailable: 'talvez' });

    expect(read?.whenUnavailable).toBe('allow');
  });

  it.each(['connectionId', 'path', 'message'] as const)(
    'recusa a conferência sem %s',
    (part) => {
      expect(toFieldCheck({ ...CHECK, [part]: '' })).toBeUndefined();
    },
  );

  it('não lê o que não é um objeto', () => {
    expect(toFieldCheck(undefined)).toBeUndefined();
    expect(toDraftCheck('x')).toBeUndefined();
  });

  it('mantém no rascunho a conferência pela metade', () => {
    expect(toDraftCheck({ path: 3 })).toEqual({
      connectionId: '',
      path: '',
      message: '',
      whenUnavailable: 'allow',
    });
  });
});

describe('parseFields com conferência', () => {
  it('mantém a conferência só no texto de primeiro nível', () => {
    const field = { id: 'f', label: 'CNPJ', type: 'text', check: CHECK };

    const [text, group] =
      parseFields([
        field,
        { id: 'g', label: 'Sócios', type: 'group', fields: [field] },
      ]) ?? [];

    expect(text.check).toEqual(CHECK);
    expect(group.fields?.[0]?.check).toBeUndefined();
  });
});
