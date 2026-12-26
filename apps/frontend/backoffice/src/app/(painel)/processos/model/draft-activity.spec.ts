import { parseDocument, serializeDocument } from './draft';
import { sanitizeBlockData } from './draft-fields';

const ACTIVITY_BLOCK = {
  id: 'call',
  type: 'automated-task',
  position: { x: 0, y: 0 },
  data: {
    label: 'Registrar',
    activityType: 'http.request.v1',
    connectionId: 'c-erp',
    inputMappings: [
      { id: 'i-1', key: 'method', expression: '"POST"' },
      { id: 'i-2', key: 'path', expression: '"/pedidos/" + entrada.id' },
    ],
    system: 'ERP',
  },
};

function documentText(blockData: Record<string, unknown>): string {
  return JSON.stringify({
    version: 2,
    lanes: [],
    graph: {
      nodes: [{ ...ACTIVITY_BLOCK, data: blockData }],
      edges: [],
    },
  });
}

describe('sanitizeBlockData: script', () => {
  it('lê o formato e o script, com as quebras de linha, sem contar ajuste', () => {
    const raw = {
      label: 'Total',
      scriptFormat: 'text/x-cel',
      script: '{\n  "total": etapas.pedido.valor\n}',
    };

    expect(sanitizeBlockData({ label: 'Total', raw })).toEqual({
      data: raw,
      adjusted: 0,
    });
  });
});

describe('sanitizeBlockData: atividade', () => {
  it('lê a atividade, a conexão e as expressões da entrada sem contar ajuste', () => {
    const result = sanitizeBlockData({
      label: 'Registrar',
      raw: ACTIVITY_BLOCK.data,
    });

    expect(result).toEqual({ data: ACTIVITY_BLOCK.data, adjusted: 0 });
  });

  it('tira atividade e conexão que não são texto e as entradas fora do formato, contando os ajustes', () => {
    const result = sanitizeBlockData({
      label: 'Registrar',
      raw: {
        label: 'Registrar',
        activityType: 7,
        connectionId: { id: 'c-erp' },
        inputMappings: [
          { id: 'i-1', key: 'method', expression: '"POST"' },
          { id: 'i-1', key: 'path', expression: '"/x"' },
          { key: 'body', expression: '"{}"' },
        ],
      },
    });

    expect(result).toEqual({
      data: {
        label: 'Registrar',
        inputMappings: [{ id: 'i-1', key: 'method', expression: '"POST"' }],
      },
      adjusted: 3,
    });
  });
});

describe('documento do rascunho: atividade', () => {
  it('grava os campos da atividade no documento como o desenho define', () => {
    const reading = parseDocument(documentText(ACTIVITY_BLOCK.data));
    const text = reading === null ? '' : serializeDocument(reading.document);

    expect(JSON.parse(text).graph.nodes[0]).toEqual(ACTIVITY_BLOCK);
  });

  it('não grava a lista de entradas vazia nem campos ausentes', () => {
    const reading = parseDocument(
      documentText({ label: 'Registrar', activityType: 'email.send.v1' }),
    );
    const text = reading === null ? '' : serializeDocument(reading.document);

    expect(JSON.parse(text).graph.nodes[0].data).toEqual({
      label: 'Registrar',
      activityType: 'email.send.v1',
    });
  });
});
