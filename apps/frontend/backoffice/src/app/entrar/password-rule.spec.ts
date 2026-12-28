import { passwordRequirements } from './password-rule';
import { RULE } from './sign-in-test-kit';

function missing(password: string): readonly string[] {
  return passwordRequirements({ rule: RULE, password })
    .filter(({ met }) => !met)
    .map(({ label }) => label);
}

describe('regra da senha, como o servidor a confere', () => {
  it('conta caracteres, e não unidades de UTF-16', () => {
    expect(missing('Aa1!😀😀😀')).toEqual(['Pelo menos 8 caracteres']);
    expect(missing('Aa1!😀😀😀😀')).toEqual([]);
  });

  it('só aceita letras e número ASCII', () => {
    expect(missing('ÉÁÍéáí!١')).toEqual([
      'Uma letra minúscula',
      'Uma letra maiúscula',
      'Um número',
    ]);
  });

  it.each([...'^$*.[]{}()?-"!@#%&/\\,><\':;|_~`=+'])(
    'aceita %s como símbolo',
    (symbol) => {
      expect(missing(`Abcdef1${symbol}`)).toEqual([]);
    },
  );

  it('aceita o espaço do meio como símbolo', () => {
    expect(missing('Abcd ef1')).toEqual([]);
  });

  it.each([' Abcdef1', 'Abcdef1 '])(
    'recusa o espaço na ponta de "%s"',
    (password) => {
      expect(missing(password)).toEqual(['Sem espaço no começo nem no fim']);
    },
  );

  it.each(['Abcdefg1é', 'Abcdefg1£'])('não toma %s por símbolo', (password) => {
    expect(missing(password)).toEqual(['Um símbolo, como ! ou @']);
  });
});
