/** Abrir e salvar um rascunho com contrato importado não perde o vínculo, nem HTTP nem SOAP. */
import { CONTRACT_DECLARATIONS, HTTP_CONTRACT } from './contracts-test-kit';
import type { Declarations } from './declarations';
import { DOCUMENT_VERSION } from './document';
import { parseDocument, serializeDocument } from './draft';
import { readBinding, readContract, readEndPoint } from './draft-contracts';

function savedText(declarations: Declarations): string {
  return serializeDocument({
    version: DOCUMENT_VERSION,
    lanes: [],
    graph: { nodes: [], edges: [] },
    declarations,
  });
}

describe('rascunho com contrato importado', () => {
  const text = savedText(CONTRACT_DECLARATIONS);
  const parsed = parseDocument(text);

  it('lê o documento sem ajuste nenhum', () => {
    expect(parsed?.adjusted).toBe(0);
    expect(parsed?.document.declarations).toEqual(CONTRACT_DECLARATIONS);
  });

  it('salva de volta o mesmo conteúdo, com o vínculo inteiro e sem nulo', () => {
    const declarations = parsed?.document.declarations as Declarations;

    expect(JSON.parse(savedText(declarations))).toEqual(JSON.parse(text));
    expect(text).not.toContain('null');
    expect(text).toContain('"implementationRef":"Binding_reservar"');
  });

  it('não grava os membros quando não há contrato', () => {
    const saved = savedText({
      ...CONTRACT_DECLARATIONS,
      endPoints: [],
      serviceContracts: [],
    });

    expect(saved).not.toContain('serviceContracts');
    expect(saved).not.toContain('endPoints');
  });
});

describe('leitura do que está fora da forma', () => {
  const [binding] = HTTP_CONTRACT.bindings;

  it.each([
    ['sem chave de origem', { id: 'b', transport: 'http' }],
    ['com transporte desconhecido', { ...binding, transport: 'grpc' }],
    ['HTTP sem o bloco', { id: 'b', sourceKey: 'k', transport: 'http' }],
    ['SOAP sem o bloco', { id: 'b', sourceKey: 'k', transport: 'soap' }],
    [
      'com lugar de campo desconhecido',
      {
        ...binding,
        http: {
          method: 'GET',
          path: '/',
          input: [{ field: 'a', in: 'cookie', name: 'a' }],
          output: [],
          faults: [],
        },
      },
    ],
    [
      'SOAP de outra versão',
      { id: 'b', sourceKey: 'k', transport: 'soap', soap: { version: '2' } },
    ],
  ])('recusa o vínculo %s', (_case, value) => {
    expect(readBinding(value)).toBeNull();
  });

  it('conta como ajuste o vínculo que sai do contrato', () => {
    const tally = { count: 0 };

    const contract = readContract(
      { ...HTTP_CONTRACT, bindings: [binding, {}] },
      tally,
    );

    expect(contract?.bindings).toEqual([binding]);
    expect(tally.count).toBe(1);
  });

  it.each([
    ['sem nome', { ...HTTP_CONTRACT, name: undefined }],
    ['sem origem', { ...HTTP_CONTRACT, source: {} }],
  ])('recusa o contrato %s', (_case, value) => {
    expect(readContract(value, { count: 0 })).toBeNull();
  });

  it('recusa o ponto de acesso sem id e tira a conexão que não é texto', () => {
    const tally = { count: 0 };

    expect(readEndPoint({}, tally)).toBeNull();
    expect(readEndPoint({ id: 'e', connectionId: 3 }, tally)).toEqual({
      id: 'e',
    });
    expect(tally.count).toBe(1);
  });
});
