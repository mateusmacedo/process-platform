import { FIELDS_BY_KIND } from './conversion';
import { sanitizeBlockData } from './draft-fields';
import { readRepetition } from './draft-repetition';
import type { StepRepetition } from './repetition';

const FULL: StepRepetition = {
  mode: 'parallel',
  maxConcurrency: 3,
  source: { kind: 'list', expression: 'etapas.pedido.itens' },
  completionCondition: 'repeticao.concluidas >= 1.0',
};

describe('leitura da repetição de um rascunho', () => {
  it('lê e grava de volta a mesma repetição', () => {
    const { data, adjusted } = sanitizeBlockData({
      raw: { label: 'Cotar', repetition: FULL },
      label: 'Cotar',
    });

    expect(data.repetition).toStrictEqual(FULL);
    expect(adjusted).toBe(0);
    expect(JSON.parse(JSON.stringify(data)).repetition).toEqual(FULL);
  });

  it('não acusa ajuste em quem não se repete', () => {
    expect(readRepetition(undefined)).toEqual({
      value: undefined,
      adjusted: false,
    });
  });

  it('guarda o teto fora da faixa, para a validação apontar', () => {
    expect(readRepetition({ ...FULL, maxConcurrency: 500 })).toEqual({
      value: { ...FULL, maxConcurrency: 500 },
      adjusted: false,
    });
  });

  it.each([
    { name: 'texto solto', raw: 'sim' },
    { name: 'modo desconhecido', raw: { ...FULL, mode: 'random' } },
    { name: 'origem ausente', raw: { mode: 'parallel' } },
    {
      name: 'origem desconhecida',
      raw: { ...FULL, source: { kind: 'table' } },
    },
  ])('tira a repetição sem sentido: $name', ({ raw }) => {
    expect(readRepetition(raw)).toEqual({ value: undefined, adjusted: true });
  });

  it('tira o teto de quem abre uma de cada vez e a expressão de quem se repete por candidato', () => {
    const { value, adjusted } = readRepetition({
      mode: 'sequential',
      maxConcurrency: 3,
      source: { kind: 'candidates', expression: '3' },
    });

    expect(value).toStrictEqual({
      mode: 'sequential',
      source: { kind: 'candidates' },
    });
    expect(adjusted).toBe(true);
  });

  it('tira o teto escrito em texto', () => {
    const { value, adjusted } = readRepetition({
      ...FULL,
      maxConcurrency: '3',
    });

    expect(value).not.toHaveProperty('maxConcurrency');
    expect(adjusted).toBe(true);
  });

  it('é um campo só da tarefa de pessoa e da aprovação', () => {
    const kinds = Object.entries(FIELDS_BY_KIND)
      .filter(([, fields]) => fields.includes('repetition'))
      .map(([kind]) => kind);

    expect(kinds).toEqual(['human-task', 'approval']);
  });
});
