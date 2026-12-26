import { usePanelApi } from '@/shared/api/panel-api-context';
import { messageErrorMessage } from '@/shared/api/run-errors';
import type { MessageWait } from '@/shared/process/message-wait';
import type { UnknownRecord } from '@/shared/process/stored-values';
import {
  type Registration,
  useRegistration,
} from '@/shared/process/use-registration';

import type { StructureField } from '../model/structure-fields';

const DONE_TEXT =
  'Mensagem registrada. A etapa segue quando o processo aplicar a mensagem.';

/** A espera que recebe a mensagem e os campos que ela leva, pela estrutura declarada na versão da execução. */
export interface MessageRequest {
  readonly wait: MessageWait;
  readonly fields: readonly StructureField[];
}

/** Os dados da mensagem, pelo nome do campo; sem eles, ela não leva dados. */
export type MessageValues = UnknownRecord | undefined;

/** A janela de registrar a mensagem; o que se registra são os dados dela. */
export type MessageSending = Registration<MessageRequest, MessageValues>;

export interface UseMessageParams {
  readonly workspaceId: string;
  readonly runId: string;
  /** O serviço aceitou a mensagem: a janela fecha, e a tela mostra o aviso e lê de novo. */
  readonly onDone: (message: string) => void;
}

/** Registrar uma mensagem numa etapa que a espera, pelo serviço `run`. */
export function useMessage(params: UseMessageParams): MessageSending {
  const { workspaceId, runId, onDone } = params;
  const { runs: api } = usePanelApi();
  return useRegistration<MessageRequest, MessageValues>({
    send: ({ wait: request, payload, idempotencyKey }) =>
      api.sendMessage({
        workspaceId,
        runId,
        idempotencyKey,
        activationId: request.wait.activationId,
        messageName: request.wait.messageName,
        values: payload,
      }),
    errorText: messageErrorMessage,
    onAccepted: () => onDone(DONE_TEXT),
  });
}
