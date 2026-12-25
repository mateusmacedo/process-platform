import { useCallback, useRef, useState } from 'react';

import type { ApiError, ApiResult } from '@/shared/api/api-result';

/** O pedido que a chave identifica: o mesmo pedido repete a chave, e outro pedido ganha outra. */
interface Intent {
  readonly request: string;
  readonly key: string;
}

/** O que se registra numa espera, com a chave da intenção dele. */
export interface RegistrationRequest<W, P> {
  readonly wait: W;
  readonly payload: P;
  readonly idempotencyKey: string;
}

/** A janela de um registro: a espera nela, o pedido a caminho e a recusa do serviço, que fica dentro da janela. */
export interface Registration<W, P> {
  /** Quem recebe o registro; `null` com a janela fechada. */
  readonly wait: W | null;
  readonly busy: boolean;
  /** Por que o último registro não seguiu; vazio sem problema. */
  readonly problem: string;
  readonly open: (wait: W) => void;
  readonly close: () => void;
  readonly confirm: (payload: P) => Promise<void>;
}

export interface UseRegistrationParams<W, P> {
  readonly send: (
    request: RegistrationRequest<W, P>,
  ) => Promise<ApiResult<unknown>>;
  readonly errorText: (error: ApiError) => string;
  /** O serviço aceitou o registro: a janela já fechou, e a tela mostra o aviso e lê de novo. */
  readonly onAccepted: () => void;
}

/**
 * Registrar algo numa etapa que espera, pelo serviço `run`. A chave da intenção fica guardada até o serviço aceitar:
 * tentar de novo o mesmo pedido a repete; mudar o que se registra ou a etapa pede outra.
 *
 * WHY: `open` e `close` mantêm a identidade entre as renderizações, para quem os recebe por contexto não renderizar de
 * novo a cada mudança da janela.
 */
export function useRegistration<W, P>(
  params: UseRegistrationParams<W, P>,
): Registration<W, P> {
  const { send, errorText, onAccepted } = params;
  const intent = useRef<Intent | null>(null);
  const [wait, setWait] = useState<W | null>(null);
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState('');

  async function confirm(payload: P): Promise<void> {
    if (wait === null) {
      return;
    }
    const request = JSON.stringify([wait, payload]);
    const key =
      intent.current?.request === request
        ? intent.current.key
        : crypto.randomUUID();
    intent.current = { request, key };
    setBusy(true);
    setProblem('');
    const result = await send({ wait, payload, idempotencyKey: key });
    setBusy(false);
    if (!result.ok) {
      setProblem(errorText(result.error));
      return;
    }
    intent.current = null;
    setWait(null);
    onAccepted();
  }

  const open = useCallback((next: W) => {
    intent.current = null;
    setProblem('');
    setWait(() => next);
  }, []);
  const close = useCallback(() => setWait(null), []);

  return { wait, busy, problem, open, close, confirm };
}
