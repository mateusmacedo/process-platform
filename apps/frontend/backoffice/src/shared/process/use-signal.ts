import { useCallback, useRef, useState } from 'react';

import { usePanelApi } from '@/shared/api/panel-api-context';
import { runErrorMessage } from '@/shared/api/run-errors';

import type { SignalWait } from './signal-wait';

const DONE_TEXT =
  'Sinal registrado. A etapa segue quando o processo aplicar o sinal.';

/** O pedido que a chave identifica: o mesmo pedido repete a chave, e outro pedido ganha outra. */
interface SignalIntent {
  readonly request: string;
  readonly key: string;
}

/** A janela de registrar o sinal: a espera nela, o pedido a caminho e a recusa do serviço, que fica dentro da janela. */
export interface SignalSending {
  /** A etapa que recebe o sinal; `null` com a janela fechada. */
  readonly wait: SignalWait | null;
  readonly busy: boolean;
  /** Por que o último registro não seguiu; vazio sem problema. */
  readonly problem: string;
  readonly open: (wait: SignalWait) => void;
  readonly close: () => void;
  readonly confirm: (eventName: string) => Promise<void>;
}

export interface UseSignalParams {
  readonly workspaceId: string;
  readonly runId: string;
  /** O serviço aceitou o sinal: a janela fecha, e a tela mostra o aviso e lê de novo. */
  readonly onDone: (message: string) => void;
}

/**
 * Registrar um sinal numa etapa que espera um evento, pelo serviço `run`. A chave da intenção fica guardada até o
 * serviço aceitar: tentar de novo o mesmo pedido a repete; mudar o evento ou a etapa pede outra.
 *
 * WHY: `open` e `close` mantêm a identidade entre as renderizações, para quem os recebe por contexto não renderizar de
 * novo a cada mudança da janela.
 */
export function useSignal(params: UseSignalParams): SignalSending {
  const { workspaceId, runId, onDone } = params;
  const { runs: api } = usePanelApi();
  const intent = useRef<SignalIntent | null>(null);
  const [wait, setWait] = useState<SignalWait | null>(null);
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState('');

  async function confirm(eventName: string): Promise<void> {
    if (wait === null) {
      return;
    }
    const name = eventName.trim();
    const request = `${wait.activationId}\n${name}`;
    const key =
      intent.current?.request === request
        ? intent.current.key
        : crypto.randomUUID();
    intent.current = { request, key };
    setBusy(true);
    setProblem('');
    const result = await api.sendSignal({
      workspaceId,
      runId,
      idempotencyKey: key,
      activationId: wait.activationId,
      eventName: name,
    });
    setBusy(false);
    if (!result.ok) {
      setProblem(runErrorMessage(result.error));
      return;
    }
    intent.current = null;
    setWait(null);
    onDone(DONE_TEXT);
  }

  const open = useCallback((next: SignalWait) => {
    intent.current = null;
    setProblem('');
    setWait(next);
  }, []);
  const close = useCallback(() => setWait(null), []);

  return { wait, busy, problem, open, close, confirm };
}
