import { inUseMessage, withDocumentation } from './definitions-types';

describe('inUseMessage', () => {
  it('diz os três primeiros lugares e quantos sobram', () => {
    expect(inUseMessage(['A', 'B'])).toBe(
      'Não dá para remover: está em uso em A, B.',
    );
    expect(inUseMessage(['A', 'B', 'C', 'D', 'E'])).toBe(
      'Não dá para remover: está em uso em A, B, C e mais 2.',
    );
  });
});

describe('withDocumentation', () => {
  const others = [{ text: 'primeiro' }, { text: 'segundo' }];

  it('troca o primeiro texto e mantém os demais', () => {
    expect(withDocumentation({ documentation: others, text: 'novo' })).toEqual([
      { text: 'novo' },
      { text: 'segundo' },
    ]);
  });

  it('tira o primeiro quando o texto fica vazio', () => {
    expect(withDocumentation({ documentation: others, text: '' })).toEqual([
      { text: 'segundo' },
    ]);
    expect(
      withDocumentation({ documentation: [{ text: 'só' }], text: '' }),
    ).toBeUndefined();
    expect(withDocumentation({ documentation: undefined, text: '' })).toBe(
      undefined,
    );
  });
});
