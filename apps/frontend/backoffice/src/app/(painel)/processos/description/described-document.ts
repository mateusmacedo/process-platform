import type { ProcessDocumentPayload } from '@/shared/api/process-contract';

import { DOCUMENT_VERSION } from '../model/document';

/** O documento vazio com que nasce o processo criado pela descrição. */
export const DESCRIBED_DOCUMENT: ProcessDocumentPayload = {
  version: DOCUMENT_VERSION,
  lanes: [],
  graph: { nodes: [], edges: [] },
};
