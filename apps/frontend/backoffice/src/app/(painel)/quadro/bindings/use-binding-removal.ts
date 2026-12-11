import { useRef, useState } from 'react';

import type { BindingData } from '@/shared/api/binding-contract';
import { boardErrorMessage } from '@/shared/api/board-errors';
import type { OnBoard } from '@/shared/api/board-routes';
import { usePanelApi } from '@/shared/api/panel-api-context';

export interface BindingRemovalState {
  readonly busy: boolean;
  /** Por que a última remoção não gravou, em PT-BR; `undefined` sem falha. */
  readonly failure?: string;
  /** Remove o vínculo na versão lida; devolve a versão inativa ou `null` quando ela não gravou. */
  readonly remove: (binding: BindingData) => Promise<BindingData | null>;
}

const PRECONDITION_FAILED = 412;

export interface UseBindingRemovalParams {
  readonly on: OnBoard;
  /** O vínculo mudou em outro lugar (`412`): a tela relê os vínculos. */
  readonly onStale: () => void;
}

/**
 * A remoção de um vínculo pela tela, com a chave da intenção: a mesma em cada nova tentativa, até a remoção gravar.
 */
export function useBindingRemoval(
  params: UseBindingRemovalParams,
): BindingRemovalState {
  const { on, onStale } = params;
  const { bindings } = usePanelApi();
  const intentKey = useRef<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState<string | undefined>();

  function keyOfIntent(): string {
    intentKey.current ??= crypto.randomUUID();
    return intentKey.current;
  }

  async function remove(binding: BindingData): Promise<BindingData | null> {
    setBusy(true);
    setFailure(undefined);
    const result = await bindings.removeBinding({
      ...on,
      bindingKey: binding.bindingKey,
      idempotencyKey: keyOfIntent(),
      revision: binding.version,
    });
    setBusy(false);
    if (result.ok) {
      intentKey.current = null;
      return result.value;
    }
    if (result.error.status === PRECONDITION_FAILED) {
      onStale();
    }
    setFailure(boardErrorMessage(result.error));
    return null;
  }

  return { busy, failure, remove };
}
