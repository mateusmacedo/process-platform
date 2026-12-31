import {
  ABOVE,
  BROKEN,
  CASE_IDS,
  referenceDocument,
} from '../reference-flow.spec.fixture';
import { brokenDataDocument, proposeRows } from './propose-rows';

function rows(examples?: Parameters<typeof proposeRows>[0]['examples']) {
  const { graph } = referenceDocument();
  return proposeRows({ graph, decisionId: 'alcada', examples });
}

function formOf(id: string) {
  return rows().find((row) => row.id === id)?.values.pedir ?? {};
}

describe('proposeRows', () => {
  it('propõe os seis casos da fronteira, nesta ordem', () => {
    expect(rows().map((row) => row.id)).toEqual(CASE_IDS);
  });

  it('propõe o limite e os vizinhos dele', () => {
    expect(formOf('below-limit')).toMatchObject({ 'f-valor': '999.99' });
    expect(formOf('at-limit')).toMatchObject({ 'f-valor': '1000' });
    expect(formOf('above-limit')).toMatchObject({ 'f-valor': '1000.01' });
  });

  it('propõe urgente com e sem justificativa e o obrigatório ausente', () => {
    expect(formOf('at-limit')['f-urgente']).toBe(true);
    expect(formOf('at-limit')['f-just']).toBeTruthy();
    expect(formOf('urgent-without-justification')['f-urgente']).toBe(true);
    expect(formOf('urgent-without-justification')['f-just']).toBeFalsy();
    expect(formOf('missing-amount')['f-valor']).toBeFalsy();
  });

  it('nunca preenche o esperado, que é da pessoa', () => {
    expect(rows().map((row) => row.expected)).toEqual(CASE_IDS.map(() => null));
  });

  it('só o sexto caso roda sobre o desenho com o dado inexistente', () => {
    expect(rows().filter((row) => row.brokenData)).toEqual([
      expect.objectContaining({ id: 'evaluation-error' }),
    ]);
  });

  it('acrescenta os exemplos da proposta como linhas sugeridas, sem esperado', () => {
    const suggested = rows([
      {
        values: [{ nodeId: 'pedir', dataKey: 'valor', value: '5000' }],
        expectedBranchId: 'alto',
      },
    ]).slice(CASE_IDS.length);

    expect(suggested).toEqual([
      expect.objectContaining({
        values: { pedir: expect.objectContaining({ 'f-valor': '5000' }) },
        expected: null,
      }),
    ]);
  });
});

describe('brokenDataDocument', () => {
  it('troca na cópia o dado da condição por um que não existe', () => {
    const original = referenceDocument();

    const broken = brokenDataDocument({
      document: original,
      decisionId: 'alcada',
    });

    expect(JSON.stringify(broken)).toContain(BROKEN);
    expect(original).toEqual(referenceDocument(ABOVE));
  });

  it('não se aplica quando a condição não pode falhar', () => {
    const document = referenceDocument('');

    expect(brokenDataDocument({ document, decisionId: 'alcada' })).toBeNull();
  });
});
