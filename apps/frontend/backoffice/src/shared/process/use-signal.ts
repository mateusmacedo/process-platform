import { usePanelApi } from '@/shared/api/panel-api-context';
import { runErrorMessage } from '@/shared/api/run-errors';

import type { SignalWait } from './signal-wait';
import { type Registration, useRegistration } from './use-registration';

const DONE_TEXT =
  'Sinal registrado. A etapa segue quando o processo aplicar o sinal.';

/** A janela de registrar o sinal; o que se registra é o nome do evento. */
export type SignalSending = Registration<SignalWait, string>;

export interface UseSignalParams {
  readonly workspaceId: string;
  readonly runId: string;
  /** O serviço aceitou o sinal: a janela fecha, e a tela mostra o aviso e lê de novo. */
  readonly onDone: (message: string) => void;
}

/** Registrar um sinal numa etapa que espera um evento, pelo serviço `run`. */
export function useSignal(params: UseSignalParams): SignalSending {
  const { workspaceId, runId, onDone } = params;
  const { runs: api } = usePanelApi();
  return useRegistration<SignalWait, string>({
    send: ({ wait, payload, idempotencyKey }) =>
      api.sendSignal({
        workspaceId,
        runId,
        idempotencyKey,
        activationId: wait.activationId,
        eventName: payload.trim(),
      }),
    errorText: runErrorMessage,
    onAccepted: () => onDone(DONE_TEXT),
  });
}
