import type { ProcessDocumentPayload } from '@/shared/api/process-contract';
import { isRecord } from '@/shared/process/stored-values';

import type { Graph } from './model/blocks';
import { DOCUMENT_VERSION } from './model/document';
import { parseDocument, serializeDocument } from './model/draft';

/**
 * O documento que o serviço guarda, lido do texto que o editor grava; `null` quando o texto não é um objeto JSON.
 *
 * WHY: o erro de leitura é descartado porque o texto vem do editor e sempre é JSON; um texto que não se lê não tem o
 * que enviar ao serviço.
 */
export function payloadOfText(text: string): ProcessDocumentPayload | null {
  try {
    const value: unknown = JSON.parse(text);
    return isRecord(value) ? value : null;
  } catch {
    return null;
  }
}

/**
 * O texto do documento que o serviço devolveu, no formato do editor: ler e gravar de novo ignora a ordem das chaves
 * que o serviço escolheu, para dois desenhos iguais darem o mesmo texto.
 */
export function textOfPayload(payload: ProcessDocumentPayload): string {
  const text = JSON.stringify(payload);
  const reading = parseDocument(text);
  return reading === null ? text : serializeDocument(reading.document);
}

/** O documento com que um processo novo nasce: o desenho de exemplo, sem raias. */
export function sampleDocument(sample: Graph): ProcessDocumentPayload {
  const text = serializeDocument({
    version: DOCUMENT_VERSION,
    lanes: [],
    graph: sample,
  });
  return payloadOfText(text) ?? {};
}
