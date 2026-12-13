import { toFieldValues } from './field-values-contract';

describe('toFieldValues', () => {
  it('lê o texto e a marca de cada campo pelo id', () => {
    expect(toFieldValues({ 'f-total': '1000', 'f-ok': true })).toEqual({
      'f-total': '1000',
      'f-ok': true,
    });
  });

  it('transforma o número no texto dele', () => {
    expect(toFieldValues({ 'f-total': 1500 })).toEqual({ 'f-total': '1500' });
  });

  it('lê a lista de valores como as linhas de texto dela, com o número como texto', () => {
    expect(toFieldValues({ 'f-list': ['a', 2.5] })).toEqual({
      'f-list': ['a', '2.5'],
    });
  });

  it('deixa de fora o valor que não é texto, número, marca nem lista deles', () => {
    expect(
      toFieldValues({ 'f-list': ['a', true], 'f-none': null, 'f-obj': {} }),
    ).toEqual({});
  });

  it('devolve vazio sem o campo ou fora do formato', () => {
    expect(toFieldValues(undefined)).toEqual({});
    expect(toFieldValues(['a'])).toEqual({});
  });
});
