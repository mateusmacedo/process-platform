import type { RunData } from '@/shared/api/run-contract';
import {
  type CollectionItem,
  collectionItemText,
} from '@/shared/process/collection-item';
import {
  type MessageWait,
  messageWaitsOf,
} from '@/shared/process/message-wait';

import type { Declarations } from '../model/declarations';
import { reachesEveryWait } from '../model/message-criterion';
import type { StepMessageWait } from '../viewer/step-details';

export interface MessageReachParams {
  readonly run: RunData;
  /** As definições da versão, de onde sai se a espera é por predicado. */
  readonly declarations: Declarations;
}

interface WaitTextParams {
  readonly wait: MessageWait;
  readonly item: CollectionItem | undefined;
}

/** Quem espera, em poucas palavras: a etapa, o item dela no "para cada" e a borda, quando é uma que espera. */
function waitText({ wait, item }: WaitTextParams): string {
  const parts = [wait.stepName];
  if (item !== undefined) {
    parts.push(collectionItemText(item));
  }
  if (wait.exception !== null) {
    parts.push(`pela borda "${wait.exception.name || 'sem nome'}"`);
  }
  return parts.join(', ');
}

/**
 * As mensagens que a execução espera, cada uma com as outras esperas a que a mesma mensagem chega.
 *
 * NOTE: a leitura traz só as esperas desta execução. A mesma mensagem pode chegar também às de outra que tenha o mesmo
 * valor na chave, e a tela não as conhece.
 */
export function messageWaitsWithReach({
  run,
  declarations,
}: MessageReachParams): readonly StepMessageWait[] {
  const waits = messageWaitsOf(run);
  const items = new Map<string, CollectionItem | undefined>();
  for (const { activationId, item } of run.activations) {
    items.set(activationId, item);
  }
  const hasValue = (keyId: string) =>
    run.correlationKeys.some(
      ({ key, missing }) => key === keyId && missing.length === 0,
    );
  return waits.map((wait) => {
    const { messageName } = wait;
    if (!reachesEveryWait({ messageName, declarations, hasValue })) {
      return wait;
    }
    const alsoReaches: string[] = [];
    for (const other of waits) {
      if (other !== wait && other.messageName === messageName) {
        const item = items.get(other.activationId);
        alsoReaches.push(waitText({ wait: other, item }));
      }
    }
    return { ...wait, alsoReaches };
  });
}
