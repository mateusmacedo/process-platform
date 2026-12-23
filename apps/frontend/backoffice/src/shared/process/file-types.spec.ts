import conformance from '@org/contracts/conformance/file-types.json';

import {
  acceptedExtensions,
  FILE_EXTENSIONS,
  FILE_TYPES,
  MAX_FILE_BYTES,
  mediaTypeOf,
} from './file-types';

describe('catálogo de arquivos', () => {
  it('é o mesmo do contrato comum', () => {
    const catalog = conformance.types.map(({ type, extensions }) => [
      type,
      extensions,
    ]);
    expect(Object.entries(FILE_EXTENSIONS)).toEqual(catalog);
    expect(FILE_TYPES).toEqual(conformance.types.map(({ type }) => type));
    expect(MAX_FILE_BYTES).toBe(conformance.maxBytes);
  });

  it('tira o tipo do conteúdo da extensão, sem olhar a caixa', () => {
    expect(mediaTypeOf({ name: 'A.PDF', types: ['pdf'] })).toBe(
      'application/pdf',
    );
    expect(mediaTypeOf({ name: 'a.png', types: ['pdf', 'image'] })).toBe(
      'image/png',
    );
  });

  it('recusa o nome sem extensão, o oculto e o tipo que o campo não aceita', () => {
    expect(mediaTypeOf({ name: 'contrato', types: ['pdf'] })).toBeUndefined();
    expect(mediaTypeOf({ name: '.pdf', types: ['pdf'] })).toBeUndefined();
    expect(mediaTypeOf({ name: 'a.svg', types: ['image'] })).toBeUndefined();
    expect(mediaTypeOf({ name: 'a.txt', types: ['pdf'] })).toBeUndefined();
  });

  it('monta o accept do seletor', () => {
    expect(acceptedExtensions(['pdf', 'text'])).toBe('.pdf,.txt');
  });
});
