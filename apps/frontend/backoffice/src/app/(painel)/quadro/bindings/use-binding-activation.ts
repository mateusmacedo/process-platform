import { useRef, useState } from 'react';

import type { BindingData } from '@/shared/api/binding-contract';
import {
  BOARD_ERROR_MESSAGES,
  boardErrorCode,
  boardErrorMessage,
} from '@/shared/api/board-errors';
import type { OnBoard } from '@/shared/api/board-routes';
import { usePanelApi } from '@/shared/api/panel-api-context';
import type { ProcessStart } from '@/shared/process/process-starts';

import { activationOf, type BindingDraft } from './binding-draft';
import {
  type BindingRefusals,
  NO_REFUSALS,
  refusalsOf,
} from './binding-refusals';

const PRECONDITION_FAILED = 412;

export interface ActivateParams {
  readonly draft: BindingDraft;
  readonly bindingKey: string;
  /** Os marcos da versão escolhida. */
  readonly milestones: readonly string[];
  /** Os Inícios da versão escolhida. */
  readonly starts: readonly ProcessStart[];
}

export interface BindingActivationState {
  readonly busy: boolean;
  /** Por que a última ativação não gravou, em PT-BR; `undefined` sem falha. */
  readonly failure?: string;
  /** Os motivos do `422 binding_invalid`, cada um no campo dele. */
  readonly refusals: BindingRefusals;
  /** Ativa o rascunho; devolve o vínculo gravado ou `null` quando ele não gravou. */
  readonly activate: (params: ActivateParams) => Promise<BindingData | null>;
  /** O rascunho mudou: a próxima ativação é outra intenção, e os erros da anterior saem. */
  readonly changed: () => void;
}

export interface UseBindingActivationParams {
  readonly on: OnBoard;
  /** O vínculo mudou em outro lugar (`412`): a tela relê os vínculos. */
  readonly onStale: () => void;
}

/**
 * A ativação de um vínculo pela tela, com a chave da intenção: a mesma em cada nova tentativa do mesmo rascunho, e
 * outra quando ele muda.
 */
export function useBindingActivation(
  params: UseBindingActivationParams,
): BindingActivationState {
  const { on, onStale } = params;
  const { bindings } = usePanelApi();
  const intentKey = useRef<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState<string | undefined>();
  const [refusals, setRefusals] = useState<BindingRefusals>(NO_REFUSALS);

  function keyOfIntent(): string {
    intentKey.current ??= crypto.randomUUID();
    return intentKey.current;
  }

  async function activate(params: ActivateParams): Promise<BindingData | null> {
    const activation = activationOf({
      on,
      ...params,
      idempotencyKey: keyOfIntent(),
    });
    setBusy(true);
    setFailure(undefined);
    setRefusals(NO_REFUSALS);
    const result = await bindings.activateBinding(activation);
    setBusy(false);
    if (result.ok) {
      intentKey.current = null;
      return result.value;
    }
    const { error } = result;
    if (error.status === PRECONDITION_FAILED) {
      onStale();
    }
    const invalid = boardErrorCode(error) === 'binding_invalid';
    setFailure(
      invalid ? BOARD_ERROR_MESSAGES.binding_invalid : boardErrorMessage(error),
    );
    if (invalid) {
      const fields = error.problem?.fields ?? [];
      setRefusals(refusalsOf({ fields, activation }));
    }
    return null;
  }

  function changed() {
    intentKey.current = null;
    setFailure(undefined);
    setRefusals(NO_REFUSALS);
  }

  return { busy, failure, refusals, activate, changed };
}
