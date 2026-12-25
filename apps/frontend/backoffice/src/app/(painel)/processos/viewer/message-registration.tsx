'use client';

import { createContext, type ReactNode, useContext } from 'react';

import { MessageDialog } from './message-dialog';
import { type MessageRequest, useMessage } from './use-message';

type RegisterMessage = (request: MessageRequest) => void;

const MessageRegistrationContext = createContext<RegisterMessage | undefined>(
  undefined,
);

export interface MessageRegistrationProps {
  readonly workspaceId: string;
  readonly runId: string;
  /** Se quem vê pode registrar a mensagem agora: a permissão e a execução em andamento ou pausada. */
  readonly enabled: boolean;
  /** O serviço aceitou a mensagem: a janela fecha, e a tela mostra o aviso e lê de novo. */
  readonly onDone: (message: string) => void;
  readonly children: ReactNode;
}

/**
 * A janela de registrar a mensagem e o estado dela, para o que está dentro abri-la por `useMessageRegistration`.
 *
 * WHY: o estado fica aqui, e o diagrama chega como `children`, pelo mesmo motivo do registro do sinal: abrir ou fechar a
 * janela não renderiza o diagrama de novo.
 */
export function MessageRegistration({
  workspaceId,
  runId,
  enabled,
  onDone,
  children,
}: Readonly<MessageRegistrationProps>) {
  const message = useMessage({ workspaceId, runId, onDone });
  return (
    <MessageRegistrationContext value={enabled ? message.open : undefined}>
      {children}
      <MessageDialog
        request={message.wait}
        busy={message.busy}
        problem={message.problem}
        onConfirm={message.confirm}
        onCancel={message.close}
      />
    </MessageRegistrationContext>
  );
}

/** Abre o registro de uma mensagem; `undefined` sem `MessageRegistration` por perto ou quando ele não vale agora. */
export function useMessageRegistration(): RegisterMessage | undefined {
  return useContext(MessageRegistrationContext);
}
