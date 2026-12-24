import { normalizedText } from './text-match';

describe('normalizedText', () => {
  it('tira o acento, a maiúscula e os espaços das pontas', () => {
    expect(normalizedText('  Decisão Exclusiva ')).toBe('decisao exclusiva');
    expect(normalizedText('CONDIÇÃO')).toBe('condicao');
  });

  it('devolve vazio para o texto só de espaços', () => {
    expect(normalizedText('   ')).toBe('');
  });
});
