import { useState } from 'react';

import { useAbandonReport } from '@/shared/hooks/use-abandon-report';

import { parseDocument } from './model/draft';
import { type EditorPublication, publishBlocker } from './publication';
import type { EditorValidation } from './use-document-validation';
import type { DraftState } from './use-draft';

export type PublishTone = 'success' | 'danger';

/** Resultado da última publicação, para a tela. */
export interface PublishFeedback {
  readonly tone: PublishTone;
  readonly text: string;
}

export interface UsePublishParams {
  readonly validation: EditorValidation;
  readonly draft: DraftState;
  readonly publication: EditorPublication;
}

export interface PublishState {
  /** Por que não dá para publicar agora; `null` quando dá. */
  readonly blocker: string | null;
  readonly publishing: boolean;
  readonly feedback: PublishFeedback | null;
  readonly publish: () => Promise<void>;
}

/**
 * Publicação do processo aberto: confere os erros e pede a versão da revisão gravada do rascunho. Depois de publicar,
 * o rascunho conta como salvo, porque a versão sai do mesmo texto. Quando o serviço recusa o grafo, os problemas que
 * ele devolve vão para os blocos, como os da validação. Quando a gravação falha, a versão não entra no processo, e
 * publicar de novo é a nova tentativa.
 */
export function usePublish(params: UsePublishParams): PublishState {
  const { validation, draft, publication } = params;
  const [publishing, setPublishing] = useState(false);
  const [feedback, setFeedback] = useState<PublishFeedback | null>(null);
  const [attempted, setAttempted] = useState(false);
  const tracking = useAbandonReport({
    action: 'publish_version',
    value: attempted,
    pristine: false,
  });
  const blocker = publishBlocker({
    errors: validation.errors,
    validating: validation.status === 'validating',
    text: draft.text,
    latest: publication.latest,
  });

  async function publish() {
    const reading = parseDocument(draft.text);
    if (publishing || blocker !== null || reading === null) {
      return;
    }
    const snapshot = draft.text;
    setPublishing(true);
    setFeedback(null);
    setAttempted(true);
    const outcome = await publication.publish({ documentText: snapshot });
    setPublishing(false);
    if (outcome.kind === 'published') {
      tracking.succeeded();
      setAttempted(false);
      draft.markSaved(snapshot);
      setFeedback({
        tone: 'success',
        text: `Versão ${outcome.version} publicada.`,
      });
    } else if (outcome.kind === 'refused') {
      tracking.failed();
      setFeedback({ tone: 'danger', text: outcome.message });
      if (outcome.issues !== undefined) {
        validation.adopt({ text: snapshot, issues: outcome.issues });
      }
    } else {
      tracking.failed();
      setFeedback({
        tone: 'danger',
        text: 'A versão não pôde ser gravada no servidor. A edição continua aqui.',
      });
    }
  }

  return { blocker, publishing, feedback, publish };
}
