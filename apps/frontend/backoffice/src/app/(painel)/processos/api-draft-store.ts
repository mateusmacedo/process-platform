import type { ProcessApi } from '@/shared/api/process-api';
import type { ProcessDraft } from '@/shared/api/process-contract';
import {
  PROCESS_ERROR_MESSAGES,
  processErrorMessage,
} from '@/shared/api/process-errors';
import { createIntentKeys } from '@/shared/hooks/use-intent-key';
import { payloadOfText, textOfPayload } from './document-payload';
import type { DraftStore } from './use-draft';

/** A gravação que esperou a escolha de quem edita, porque o rascunho mudou em outro lugar. */
export interface DraftConflict {
  /** Motivo em PT-BR, pronto para a tela. */
  readonly message: string;
}

export interface ApiDraftStoreParams {
  readonly api: ProcessApi;
  readonly workspaceId: string;
  readonly processId: string;
  /** O rascunho lido na abertura; a gravação seguinte parte da revisão dele. */
  readonly draft: ProcessDraft;
  /** Avisa que uma gravação esperou a escolha (`conflict`) ou que a escolha foi feita (`null`). */
  readonly onConflict: (conflict: DraftConflict | null) => void;
  /** Avisa que uma revisão nova foi gravada, para a tela reler o que mostra do processo. */
  readonly onSaved?: () => void;
}

/** O rascunho de um processo no serviço, na porta que o editor já usa, com a revisão que ele leu. */
export interface ApiDraftStore extends DraftStore {
  /** O id da revisão corrente do rascunho, a que a publicação confere. */
  readonly revisionId: () => string;
  /** O número da revisão corrente, para saber se uma proposta pedida sobre ela ficou obsoleta. */
  readonly revisionNumber: () => number;
  /** O texto é o que está gravado na revisão corrente: não há o que gravar antes de publicar. */
  readonly isSaved: (text: string) => boolean;
  /**
   * Grava a gravação que esperou por cima do que foi gravado em outro lugar. Devolve se gravou; a falha de rede ou de
   * servidor deixa a escolha de pé, e a tela avisa para a pessoa tentar de novo.
   */
  readonly keepMine: () => Promise<boolean>;
  /** Descarta a gravação que esperou, quando a tela é recarregada com o que está gravado. */
  readonly discard: () => void;
}

interface WaitingSave {
  readonly text: string;
  /** A revisão corrente no serviço, que a gravação por cima confere. */
  readonly currentRevisionId: string;
  readonly resolve: () => void;
  readonly reject: (error: Error) => void;
}

const CONFLICT: DraftConflict = {
  message: PROCESS_ERROR_MESSAGES.precondition_failed,
};

/**
 * O rascunho como porta do editor. A abertura devolve o texto lido; a gravação confere a revisão lida (`If-Match`) e,
 * quando o serviço diz que ela já não é a corrente, espera a escolha: manter a gravação por cima ou descartá-la. A
 * falha de rede ou de servidor rejeita, como o adaptador anterior.
 */
export function createApiDraftStore(
  params: ApiDraftStoreParams,
): ApiDraftStore {
  const { api, workspaceId, processId, draft, onConflict, onSaved } = params;
  let revisionId = draft.revision.id;
  let revisionNumber = draft.revision.number;
  let savedText = textOfPayload(draft.document);
  let waiting: WaitingSave | null = null;
  const keys = createIntentKeys();

  async function write(text: string, onRevision: string) {
    const document = payloadOfText(text);
    if (document === null) {
      throw new Error('O rascunho não pôde ser lido para gravar.');
    }
    const result = await api.saveDraft({
      workspaceId,
      processId,
      document,
      revisionId: onRevision,
      idempotencyKey: keys.current([onRevision, document]),
    });
    if (!result.ok) {
      throw new Error(processErrorMessage(result.error));
    }
    keys.renew();
    return result.value;
  }

  function waitForChoice(text: string, currentRevisionId: string) {
    return new Promise<void>((resolve, reject) => {
      waiting = { text, currentRevisionId, resolve, reject };
      onConflict(CONFLICT);
    });
  }

  return {
    load: () => savedText,
    async save(text) {
      const outcome = await write(text, revisionId);
      if (outcome.kind === 'saved') {
        revisionId = outcome.draft.revision.id;
        revisionNumber = outcome.draft.revision.number;
        savedText = text;
        onSaved?.();
        return;
      }
      await waitForChoice(text, outcome.current.revision.id);
    },
    revisionId: () => revisionId,
    revisionNumber: () => revisionNumber,
    isSaved: (text) => text === savedText,
    async keepMine() {
      const pending = waiting;
      if (pending === null) {
        return true;
      }
      try {
        const outcome = await write(pending.text, pending.currentRevisionId);
        if (outcome.kind === 'stale') {
          waiting = {
            ...pending,
            currentRevisionId: outcome.current.revision.id,
          };
          return false;
        }
        revisionId = outcome.draft.revision.id;
        revisionNumber = outcome.draft.revision.number;
        savedText = pending.text;
      } catch {
        return false;
      }
      waiting = null;
      onConflict(null);
      onSaved?.();
      pending.resolve();
      return true;
    },
    discard() {
      const pending = waiting;
      waiting = null;
      onConflict(null);
      pending?.reject(
        new Error('O rascunho foi descartado ao recarregar o processo.'),
      );
    },
  };
}
