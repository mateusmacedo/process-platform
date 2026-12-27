import { toContractReading } from './contract-reading-readers';

const LISTED = {
  source: { format: 'openapi', title: 'Estoque', version: '1.4' },
  operations: [
    {
      sourceKey: 'GET /produtos',
      name: 'Listar',
      transport: 'http',
      summary: 'GET /produtos',
      refusal: null,
    },
  ],
  declarations: null,
  notices: [{ code: 'server-ignored', path: '', message: 'Sem endereço.' }],
};

describe('toContractReading', () => {
  it('lê a lista das operações', () => {
    expect(toContractReading(LISTED)).toEqual(LISTED);
  });

  it('lê a proposta e a origem sem versão', () => {
    const reading = toContractReading({
      ...LISTED,
      source: { format: 'postman', title: 'Coleção' },
      operations: [{ ...LISTED.operations[0], refusal: 'Corpo binário.' }],
      declarations: { interfaces: [] },
    });

    expect(reading?.source.version).toBeNull();
    expect(reading?.operations[0]?.refusal).toBe('Corpo binário.');
    expect(reading?.declarations).toEqual({ interfaces: [] });
  });

  it.each([
    ['que não é objeto', null],
    ['sem origem', { ...LISTED, source: {} }],
    ['com operação incompleta', { ...LISTED, operations: [{ name: 'a' }] }],
    ['com aviso incompleto', { ...LISTED, notices: [{}] }],
    ['com proposta que não é objeto', { ...LISTED, declarations: 3 }],
  ])('recusa a resposta %s', (_case, value) => {
    expect(toContractReading(value)).toBeNull();
  });
});
