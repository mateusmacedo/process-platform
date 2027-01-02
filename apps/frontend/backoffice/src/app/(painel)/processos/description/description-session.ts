import type { ValidationTally } from '@/shared/api/assistance-contract';
import type { ProcessApi } from '@/shared/api/process-api';

import { payloadOfText } from '../document-payload';
import type { ProcessDocument } from '../model/document';
import { serializeDocument } from '../model/draft';
import type { ResumedRequest } from './use-resumable-description';

export interface ServerDraft {
  readonly revisionNumber: number;
  /** O documento como o serviço o devolveu. */
  readonly text: string;
}

/** `describe` monta o processo a partir de um texto; `instruct` muda o processo que já está aberto. */
export type DescriptionMode = 'describe' | 'instruct';

/** O que a tela de descrição precisa do processo aberto, além do estado do editor. */
export interface DescriptionSession {
  readonly mode: DescriptionMode;
  readonly workspaceId: string;
  readonly processId: string;
  /** A revisão que esta aba conhece. */
  readonly revisionNumber: () => number;
  /** A revisão que o serviço tem agora; `null` sem resposta. */
  readonly readServerDraft: () => Promise<ServerDraft | null>;
  /** As contagens da validação, sem gravar; `null` sem resposta. */
  readonly validate: (
    document: ProcessDocument,
  ) => Promise<ValidationTally | null>;
  readonly onClose: () => void;
  /** O pedido aberto antes de a aba recarregar. */
  readonly resume?: ResumedRequest;
}

export interface DescriptionSessionParams {
  readonly mode?: DescriptionMode;
  readonly api: ProcessApi;
  readonly workspaceId: string;
  readonly processId: string;
  readonly revisionNumber: () => number;
  readonly onClose: () => void;
  readonly resume?: ResumedRequest;
}

export function createDescriptionSession({
  mode = 'describe',
  api,
  workspaceId,
  processId,
  revisionNumber,
  onClose,
  resume,
}: DescriptionSessionParams): DescriptionSession {
  const on = { workspaceId, processId };
  return {
    ...on,
    mode,
    revisionNumber,
    onClose,
    resume,
    readServerDraft: async () => {
      const result = await api.readDraft(on);
      if (!result.ok) {
        return null;
      }
      const { revision, document } = result.value;
      return {
        revisionNumber: revision.number,
        text: JSON.stringify(document),
      };
    },
    validate: async (document) => {
      const payload = payloadOfText(serializeDocument(document));
      if (payload === null) {
        return null;
      }
      const result = await api.validateDocument({ ...on, document: payload });
      if (!result.ok) {
        return null;
      }
      const { issues } = result.value;
      const errors = issues.filter((issue) => issue.severity === 'error');
      return {
        errors: errors.length,
        warnings: issues.length - errors.length,
      };
    },
  };
}
