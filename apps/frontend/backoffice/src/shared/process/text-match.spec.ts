import { foldedText, normalizedText } from './text-match';

describe('foldedText', () => {
  it('tira o acento e a maiúscula', () => {
    expect(foldedText('Ação ÉPICA')).toBe('acao epica');
  });

  it('preserva os espaços das pontas', () => {
    expect(foldedText('  Decisão ')).toBe('  decisao ');
  });
});

describe('normalizedText', () => {
  it('tira o acento, a maiúscula e os espaços das pontas', () => {
    expect(normalizedText('  Decisão Exclusiva ')).toBe('decisao exclusiva');
    expect(normalizedText('CONDIÇÃO')).toBe('condicao');
  });

  it('devolve vazio para o texto só de espaços', () => {
    expect(normalizedText('   ')).toBe('');
  });
});
