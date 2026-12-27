import { useCallback, useEffect, useState } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import { sessionAllows } from '@/core/session/session-permissions';
import type { BindingData } from '@/shared/api/binding-contract';
import type { OnBoard } from '@/shared/api/board-routes';
import type { BindingStarts } from '@/shared/api/board-starts-contract';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { runErrorMessage } from '@/shared/api/run-errors';

const READ_PERMISSION = 'executions:read';

/** O que o serviço de execuções tem inscrito para os vínculos do quadro, ou por que ainda não se sabe. */
export type BoardStartsReading =
  | { readonly kind: 'loading' }
  | { readonly kind: 'failed'; readonly message: string }
  | { readonly kind: 'ready'; readonly items: readonly BindingStarts[] };

export interface BoardStartsParams {
  readonly on: OnBoard;
  readonly bindings: readonly BindingData[];
}

export interface BoardStartsState {
  /** `null` sem vínculo por evento ou sem a permissão de ver execuções: não há o que ler. */
  readonly reading: BoardStartsReading | null;
  readonly retry: () => void;
}

const LOADING: BoardStartsReading = { kind: 'loading' };

/** Os vínculos por evento e a versão de cada um: quando muda, o que o serviço tem inscrito também muda. */
function eventBindingsKey(bindings: readonly BindingData[]): string {
  return bindings
    .filter(({ trigger }) => trigger.kind === 'event')
    .map(({ bindingKey, version }) => `${bindingKey}:${version}`)
    .join(' ');
}

/** Lê os Inícios inscritos do quadro uma vez para todos os vínculos por evento; ativar ou remover um deles relê. */
export function useBoardStarts(params: BoardStartsParams): BoardStartsState {
  const { workspaceId, boardId } = params.on;
  const { runs } = usePanelApi();
  const session = useOptionalSession();
  const [reading, setReading] = useState<BoardStartsReading>(LOADING);
  const [attempt, setAttempt] = useState(0);
  const eventBindings = eventBindingsKey(params.bindings);
  const readable =
    eventBindings !== '' &&
    sessionAllows({ session, permission: READ_PERMISSION });

  // biome-ignore lint/correctness/useExhaustiveDependencies: `attempt` e `eventBindings` só pedem a releitura
  useEffect(() => {
    if (!readable) {
      return;
    }
    let current = true;
    setReading(LOADING);
    void runs.listBoardStarts({ workspaceId, boardId }).then((result) => {
      if (!current) {
        return;
      }
      setReading(
        result.ok
          ? { kind: 'ready', items: result.value }
          : { kind: 'failed', message: runErrorMessage(result.error) },
      );
    });
    return () => {
      current = false;
    };
  }, [runs, workspaceId, boardId, readable, eventBindings, attempt]);

  const retry = useCallback(() => setAttempt((value) => value + 1), []);
  return { reading: readable ? reading : null, retry };
}
