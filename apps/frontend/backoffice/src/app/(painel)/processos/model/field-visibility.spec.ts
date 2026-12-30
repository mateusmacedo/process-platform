import type { StepField } from '@/shared/process/fields';

import { ruleState, ruleSummary, withFollowedRules } from './field-visibility';

function field(id: string, extra: Partial<StepField> = {}): StepField {
  return { id, label: id, type: 'text', required: false, key: id, ...extra };
}

const TYPE = field('tipo', { label: 'Tipo de pessoa' });

function stateOf(fields: readonly StepField[], id = 'doc') {
  return ruleState({ fields, fieldId: id });
}

function doc(visibleWhen: string): StepField {
  return field('doc', { visibleWhen });
}

describe('estado da regra no formulário', () => {
  it('sem chave escrita, a regra cita a chave sugerida pelo nome', () => {
    const suggested = field('f1', { key: undefined, label: 'Tipo' });
    expect(stateOf([suggested, doc('formulario.tipo == "PJ"')]).kind).toBe(
      'simple',
    );
    expect(stateOf([suggested, doc('formulario.f1 == "PJ"')]).kind).toBe(
      'broken',
    );
  });

  it('sem regra, ou em branco, o campo aparece sempre', () => {
    expect(stateOf([TYPE, field('doc')]).kind).toBe('always');
    expect(stateOf([TYPE, doc('  ')]).kind).toBe('always');
    expect(stateOf([TYPE], 'sumiu').kind).toBe('always');
  });

  it('descreve a regra simples', () => {
    const fields = [TYPE, doc('formulario.tipo == "PJ"')];
    expect(stateOf(fields).kind).toBe('simple');
    expect(ruleSummary(stateOf(fields))).toBe(
      'Aparece quando Tipo de pessoa for igual a PJ.',
    );
  });

  it.each([
    ['checkbox', 'formulario.c == true', 'Aparece quando c estiver marcada.'],
    [
      'date',
      'formulario.c > "2026-12-20"',
      'Aparece quando c for maior que 20/12/2026.',
    ],
    ['list', 'has(formulario.c)', 'Aparece quando c tiver algum item.'],
    [
      'long-text',
      '!has(formulario.c)',
      'Aparece quando c não estiver preenchido.',
    ],
  ] as const)('escreve a frase de %s', (type, expression, sentence) => {
    const fields = [field('c', { type }), doc(expression)];
    expect(ruleSummary(stateOf(fields))).toBe(sentence);
  });

  it('a regra escrita à mão vale sem frase própria', () => {
    const state = stateOf([TYPE, doc('formulario.tipo == "a" || true')]);
    expect(state.kind).toBe('custom');
    expect(ruleSummary(state)).toBe('Aparece conforme uma regra escrita.');
  });

  it('não confunde texto entre aspas com citação', () => {
    const state = stateOf([TYPE, doc('"formulario.x" == formulario.tipo')]);
    expect(state.kind).toBe('custom');
  });

  it.each([
    [[doc('formulario.tipo == "a"'), TYPE], 'vem depois'],
    [[doc('formulario.tipo == "a"')], 'não está mais no formulário'],
    [[doc('formulario.doc == "a"')], 'o próprio campo'],
    [
      [
        field('t', { type: 'choice', options: ['PF', ' Empresa '] }),
        doc('formulario.t == "PJ"'),
      ],
      'espera a opção "PJ"',
    ],
    [
      [field('t', { type: 'number' }), doc('formulario.t == "PJ"')],
      'não é do tipo dele',
    ],
  ])('avisa quando a regra deixou de valer', (fields, part) => {
    const state = stateOf(fields);
    expect(state.kind).toBe('broken');
    expect(ruleSummary(state)).toContain(part);
  });
});

describe('valor que o campo citado não responde mais', () => {
  it('guarda o campo e a comparação para a pessoa só trocar o valor', () => {
    const cited = field('t', { type: 'choice', options: ['Empresa'] });
    expect(stateOf([cited, doc('formulario.t != "PJ"')])).toMatchObject({
      kind: 'broken',
      cited,
      comparison: '!=',
    });
  });

  it('compara a opção sem os espaços das pontas', () => {
    const cited = field('t', { type: 'choice', options: ['PJ '] });
    expect(stateOf([cited, doc('formulario.t == "PJ"')]).kind).toBe('simple');
  });
});

describe('troca da chave de um campo citado', () => {
  const before = [TYPE, doc('formulario.tipo == "PJ"')];

  function renamed(key: string | undefined, rules = before) {
    const after = rules.map((item) =>
      item.id === 'tipo' ? { ...item, key } : item,
    );
    return withFollowedRules({ before: rules, after });
  }

  it('a regra simples acompanha', () => {
    expect(renamed('pessoa')[1].visibleWhen).toBe('formulario.pessoa == "PJ"');
  });

  it('a regra escrita à mão fica como está', () => {
    const rules = [TYPE, doc('formulario.tipo == "a" || true')];
    expect(renamed('pessoa', rules)[1]).toBe(rules[1]);
  });

  it('acompanha também a chave com espaço, apagada e reescrita', () => {
    const spaced = renamed('meu campo');
    const cleared = renamed(undefined, spaced as StepField[]);
    const written = renamed('novo', cleared as StepField[]);
    expect(written[1].visibleWhen).toBe('formulario.novo == "PJ"');
  });

  it('não troca de campo quando a chave digitada passa pela de outro', () => {
    const rules = [TYPE, field('tipo_x'), doc('formulario.tipo_x == "PJ"')];
    const passing = renamed('tipo_x', rules);
    expect(renamed('tipo_xy', passing as StepField[])[2]).toEqual(rules[2]);
  });

  it('não muda quando a chave escrita sai e a sugerida é a mesma', () => {
    const rules = [
      field('tipo', { label: 'Tipo' }),
      doc('formulario.tipo == "PJ"'),
    ];
    expect(renamed(undefined, rules)[1]).toBe(rules[1]);
  });

  it('acompanha mesmo com o campo citado depois', () => {
    const rules = [doc('formulario.tipo == "PJ"'), TYPE];
    expect(renamed('pessoa', rules)[0].visibleWhen).toBe(
      'formulario.pessoa == "PJ"',
    );
  });

  it('sem mudança, devolve a própria lista', () => {
    expect(withFollowedRules({ before, after: before })).toBe(before);
  });

  it('a condição da linha acompanha a chave do subcampo e a do campo do topo', () => {
    const group = (key: string): StepField =>
      field('itens', {
        type: 'group',
        fields: [
          { ...TYPE, id: 'especie', key },
          field('numero', { visibleWhen: 'linha.especie == "PJ"' }),
          field('nota', { visibleWhen: 'formulario.tipo == "PJ"' }),
        ],
      });
    const [, followed] = withFollowedRules({
      before: [TYPE, group('especie')],
      after: [{ ...TYPE, key: 'pessoa' }, group('modelo')],
    });

    expect(followed.fields?.map((item) => item.visibleWhen)).toEqual([
      undefined,
      'linha.modelo == "PJ"',
      'formulario.pessoa == "PJ"',
    ]);
  });

  it('sem mudança num grupo, devolve a própria lista', () => {
    const group = field('itens', {
      type: 'group',
      fields: [TYPE, field('numero', { visibleWhen: 'linha.tipo == "PJ"' })],
    });
    const fields = [group];

    expect(withFollowedRules({ before: fields, after: fields })).toBe(fields);
  });
});

describe('frase da regra sobre um grupo', () => {
  it.each([
    ['has(formulario.socios)', 'tiver alguma linha'],
    ['!has(formulario.socios)', 'não tiver nenhuma linha'],
  ])('%s', (visibleWhen, phrase) => {
    const fields: StepField[] = [
      { id: 'g', label: 'Sócios', type: 'group', required: false },
      { id: 'b', label: 'Obs', type: 'text', required: false, visibleWhen },
    ];

    expect(ruleSummary(ruleState({ fields, fieldId: 'b' }))).toBe(
      `Aparece quando Sócios ${phrase}.`,
    );
  });
});
