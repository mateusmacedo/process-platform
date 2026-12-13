'use client';

import { createContext, type ReactNode, useContext } from 'react';

import { SignalDialog } from './signal-dialog';
import type { SignalWait } from './signal-wait';
import { useSignal } from './use-signal';

type RegisterSignal = (wait: SignalWait) => void;

const SignalRegistrationContext = createContext<RegisterSignal | undefined>(
  undefined,
);

export interface SignalRegistrationProps {
  readonly workspaceId: string;
  readonly runId: string;
  /** Se quem vê pode registrar o sinal agora: a permissão e a execução em andamento ou pausada. */
  readonly enabled: boolean;
  /** O serviço aceitou o sinal: a janela fecha, e a tela mostra o aviso e lê de novo. */
  readonly onDone: (message: string) => void;
  readonly children: ReactNode;
}

/**
 * A janela de registrar o sinal e o estado dela, para o que está dentro abri-la por `useSignalRegistration`.
 *
 * WHY: o estado da janela fica aqui, e o diagrama chega como `children`: abrir ou fechar a janela não renderiza o
 * diagrama de novo, que é pesado (no jsdom, renderizá-lo de novo logo depois de selecionar um bloco leva o `MiniMap` do
 * React Flow a um laço de atualização).
 */
export function SignalRegistration({
  workspaceId,
  runId,
  enabled,
  onDone,
  children,
}: Readonly<SignalRegistrationProps>) {
  const signal = useSignal({ workspaceId, runId, onDone });
  return (
    <SignalRegistrationContext value={enabled ? signal.open : undefined}>
      {children}
      <SignalDialog
        wait={signal.wait}
        busy={signal.busy}
        problem={signal.problem}
        onConfirm={signal.confirm}
        onCancel={signal.close}
      />
    </SignalRegistrationContext>
  );
}

/** Abre o registro do sinal de uma etapa; `undefined` sem `SignalRegistration` por perto ou quando ele não vale agora. */
export function useSignalRegistration(): RegisterSignal | undefined {
  return useContext(SignalRegistrationContext);
}
