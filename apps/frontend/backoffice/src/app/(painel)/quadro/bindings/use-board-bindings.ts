import { useCallback, useEffect, useState } from 'react';

import type { BindingData } from '@/shared/api/binding-contract';
import { boardErrorMessage } from '@/shared/api/board-errors';
import type { OnBoard } from '@/shared/api/board-routes';
import { usePanelApi } from '@/shared/api/panel-api-context';

/** Os vínculos do quadro, ou por que ainda não se sabe: a leitura corre ou falhou. */
export type BindingsReading =
  | { readonly kind: 'loading' }
  | { readonly kind: 'failed'; readonly message: string }
  | { readonly kind: 'ready'; readonly bindings: readonly BindingData[] };

export interface BoardBindingsState {
  readonly reading: BindingsReading;
  /** Lê de novo, depois de uma falha. */
  readonly retry: () => void;
  /** Lê de novo sem tirar da tela a lista que ela mostra; a falha mantém a lista. */
  readonly reread: () => void;
  /** Põe na lista o vínculo que a ativação devolveu, no lugar da versão anterior. */
  readonly store: (binding: BindingData) => void;
  /** Tira da lista o vínculo que a remoção desativou. */
  readonly drop: (bindingKey: string) => void;
}

const LOADING: BindingsReading = { kind: 'loading' };

interface WithBindingParams {
  readonly reading: BindingsReading;
  readonly binding: BindingData;
}

function withBinding({ reading, binding }: WithBindingParams): BindingsReading {
  if (reading.kind !== 'ready') {
    return reading;
  }
  const known = reading.bindings.some(
    (item) => item.bindingKey === binding.bindingKey,
  );
  const bindings = known
    ? reading.bindings.map((item) =>
        item.bindingKey === binding.bindingKey ? binding : item,
      )
    : [...reading.bindings, binding];
  return { kind: 'ready', bindings };
}

interface WithoutBindingParams {
  readonly reading: BindingsReading;
  readonly bindingKey: string;
}

function withoutBinding({
  reading,
  bindingKey,
}: WithoutBindingParams): BindingsReading {
  if (reading.kind !== 'ready') {
    return reading;
  }
  const bindings = reading.bindings.filter(
    (item) => item.bindingKey !== bindingKey,
  );
  return { kind: 'ready', bindings };
}

/** Lê os vínculos do quadro no serviço `board` ao montar e a cada nova tentativa. */
export function useBoardBindings(on: OnBoard): BoardBindingsState {
  const { bindings: api } = usePanelApi();
  const { workspaceId, boardId } = on;
  const [reading, setReading] = useState<BindingsReading>(LOADING);
  const [attempt, setAttempt] = useState(0);

  // biome-ignore lint/correctness/useExhaustiveDependencies: `attempt` só pede a releitura
  useEffect(() => {
    let current = true;
    setReading(LOADING);
    void api.listBindings({ workspaceId, boardId }).then((result) => {
      if (!current) {
        return;
      }
      setReading(
        result.ok
          ? { kind: 'ready', bindings: result.value }
          : { kind: 'failed', message: boardErrorMessage(result.error) },
      );
    });
    return () => {
      current = false;
    };
  }, [api, workspaceId, boardId, attempt]);

  const retry = useCallback(() => setAttempt((value) => value + 1), []);
  const reread = useCallback(() => {
    void api.listBindings({ workspaceId, boardId }).then((result) => {
      if (result.ok) {
        setReading({ kind: 'ready', bindings: result.value });
      }
    });
  }, [api, workspaceId, boardId]);
  const store = useCallback(
    (binding: BindingData) =>
      setReading((previous) => withBinding({ reading: previous, binding })),
    [],
  );
  const drop = useCallback(
    (bindingKey: string) =>
      setReading((previous) =>
        withoutBinding({ reading: previous, bindingKey }),
      ),
    [],
  );
  return { reading, retry, reread, store, drop };
}
