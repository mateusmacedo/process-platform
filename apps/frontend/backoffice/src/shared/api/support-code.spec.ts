import { requestIdOf, splitSupportCode, withSupportCode } from './support-code';

describe('requestIdOf', () => {
  it.each(['req-1', '0b1f.9_C-7'])('aceita o id %s', (id) => {
    expect(requestIdOf(id)).toBe(id);
  });

  it.each([
    ['ausente', null],
    ['vazio', ''],
    ['com espaço', 'a b'],
    ['longo demais', 'a'.repeat(129)],
  ])('ignora o cabeçalho %s', (_caso, header) => {
    expect(requestIdOf(header)).toBeUndefined();
  });
});

describe('withSupportCode e splitSupportCode', () => {
  it('põe o código no fim do texto e o separa de volta', () => {
    const text = withSupportCode('O servidor encontrou um problema.', 'req-1');

    expect(text).toBe(
      'O servidor encontrou um problema. Código do atendimento: req-1',
    );
    expect(splitSupportCode(text)).toEqual({
      text: 'O servidor encontrou um problema.',
      code: 'req-1',
    });
  });

  it('mantém o texto sem código', () => {
    expect(withSupportCode('Sem código.')).toBe('Sem código.');
    expect(splitSupportCode('Sem código.')).toEqual({ text: 'Sem código.' });
  });

  it('não separa um código que não está no fim', () => {
    const text = 'Falhou. Código do atendimento: req-1. Tente de novo.';

    expect(splitSupportCode(text)).toEqual({ text });
  });
});
