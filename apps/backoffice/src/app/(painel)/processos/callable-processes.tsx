import { createContext, type ReactNode, useContext } from 'react';

import type { CallableProcess } from './model/subprocess-call';

const NONE: readonly CallableProcess[] = [];

const CallableProcessesContext =
  createContext<readonly CallableProcess[]>(NONE);

export interface CallableProcessesProviderProps {
  readonly value: readonly CallableProcess[];
  readonly children: ReactNode;
}

/** Entrega ao painel do subprocesso os outros processos do catálogo que têm versão publicada. */
export function CallableProcessesProvider({
  value,
  children,
}: Readonly<CallableProcessesProviderProps>) {
  return (
    <CallableProcessesContext.Provider value={value}>
      {children}
    </CallableProcessesContext.Provider>
  );
}

/** Os processos que o subprocesso pode chamar; fora do editor, nenhum. */
export function useCallableProcesses(): readonly CallableProcess[] {
  return useContext(CallableProcessesContext);
}
