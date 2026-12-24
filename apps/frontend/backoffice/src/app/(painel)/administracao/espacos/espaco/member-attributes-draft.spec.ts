import {
  type AttributeRow,
  attributeProblems,
  attributesOf,
  emptyRowAfter,
  rowsOf,
} from './member-attributes-draft';

function row(key: string, value: string, id = 0): AttributeRow {
  return { id, key, value };
}

const KEY_FORMAT_PROBLEM =
  'Comece com letra minúscula e use só letras minúsculas sem acento, números e _, até 40 caracteres.';

describe('atributos do membro: linhas do formulário', () => {
  it('abre uma linha por atributo e devolve os mesmos atributos', () => {
    const attributes = { filial: 'Centro', regiao: 'Sul' };

    const rows = rowsOf(attributes);

    expect(rows).toEqual([row('filial', 'Centro', 0), row('regiao', 'Sul', 1)]);
    expect(attributesOf(rows)).toEqual(attributes);
  });

  it('grava a chave e o valor sem espaços nas pontas', () => {
    expect(attributesOf([row(' regiao ', '  Sul ')])).toEqual({
      regiao: 'Sul',
    });
  });

  it('dá à linha nova um id que nenhuma outra tem', () => {
    expect(emptyRowAfter([])).toEqual(row('', '', 0));
    expect(emptyRowAfter([row('b', '1', 5), row('a', '1', 2)])).toEqual(
      row('', '', 6),
    );
  });
});

describe('atributos do membro: o que o access recusaria', () => {
  it('não aponta problema na linha certa', () => {
    expect(attributeProblems([row('regiao_2', 'Sul')]).size).toBe(0);
  });

  it.each([
    ['', 'Informe a chave.'],
    ['   ', 'Informe a chave.'],
    ['Regiao', KEY_FORMAT_PROBLEM],
    ['região', KEY_FORMAT_PROBLEM],
    ['2regiao', KEY_FORMAT_PROBLEM],
    ['regiao sul', KEY_FORMAT_PROBLEM],
    ['a'.repeat(41), KEY_FORMAT_PROBLEM],
  ])('recusa a chave "%s"', (key, problem) => {
    expect(attributeProblems([row(key, 'Sul')]).get(0)).toEqual({
      key: problem,
      value: undefined,
    });
  });

  it('aceita a chave no limite de 40 caracteres', () => {
    expect(attributeProblems([row('a'.repeat(40), 'Sul')]).size).toBe(0);
  });

  it('recusa o valor em branco', () => {
    expect(attributeProblems([row('regiao', ' ')]).get(0)?.value).toBe(
      'Informe o valor.',
    );
  });

  it('aponta a chave repetida nas duas linhas', () => {
    const problems = attributeProblems([
      row('regiao', 'Sul', 0),
      row('regiao ', 'Norte', 1),
      row('filial', 'Centro', 2),
    ]);

    const repeated = 'Esta chave já está em outro atributo.';
    expect(problems.get(0)?.key).toBe(repeated);
    expect(problems.get(1)?.key).toBe(repeated);
    expect(problems.has(2)).toBe(false);
  });
});
