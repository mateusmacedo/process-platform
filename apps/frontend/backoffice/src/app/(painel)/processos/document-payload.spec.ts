import {
  payloadOfText,
  sampleDocument,
  textOfPayload,
} from './document-payload';
import { DOCUMENT_VERSION } from './model/document';
import { parseDocument, serializeDocument } from './model/draft';
import { sampleProcess } from './model/sample-process';

describe('payloadOfText', () => {
  it('lê o texto do editor como o documento que o serviço guarda', () => {
    expect(payloadOfText('{"version":2,"lanes":[]}')).toEqual({
      version: 2,
      lanes: [],
    });
  });

  it('não lê o que não é um objeto JSON', () => {
    expect(payloadOfText('texto solto')).toBeNull();
    expect(payloadOfText('[1]')).toBeNull();
    expect(payloadOfText('3')).toBeNull();
  });
});

describe('textOfPayload', () => {
  it('devolve o texto no formato do editor, sem depender da ordem das chaves do serviço', () => {
    const text = serializeDocument({
      version: DOCUMENT_VERSION,
      lanes: [],
      graph: sampleProcess,
    });
    const reordered = JSON.parse(text) as Record<string, unknown>;
    const shuffled = {
      graph: reordered.graph,
      lanes: reordered.lanes,
      version: reordered.version,
    };

    expect(textOfPayload(shuffled)).toBe(text);
  });

  it('mantém o texto como veio quando o documento não é do editor', () => {
    expect(textOfPayload({ marca: 'x' })).toBe('{"marca":"x"}');
  });
});

describe('sampleDocument', () => {
  it('é o desenho de exemplo, sem raias, que o editor lê de volta', () => {
    const payload = sampleDocument(sampleProcess);

    const reading = parseDocument(JSON.stringify(payload));
    expect(reading?.document.lanes).toEqual([]);
    expect(reading?.document.graph.nodes).toHaveLength(
      sampleProcess.nodes.length,
    );
    expect(reading?.adjusted).toBe(0);
  });
});
