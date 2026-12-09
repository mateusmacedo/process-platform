import { createContext, type ReactNode, useContext } from 'react';

import type { CallableProcess } from './model/subprocess-call';

/** O texto de uma versão publicada, ou o motivo de não ter sido lido, em PT-BR. */
export type CallableVersionReading =
  | { readonly kind: 'ready'; readonly documentText: string }
  | { readonly kind: 'failed'; readonly message: string };

export interface CallableVersionRequest {
  readonly definitionId: string;
  readonly version: number;
}

/** O que o editor sabe dos processos que um subprocesso pode chamar, e como ler o desenho de uma versão sob demanda. */
export interface CallableSource {
  readonly processes: readonly CallableProcess[];
  readonly readVersion: (
    request: CallableVersionRequest,
  ) => Promise<CallableVersionReading>;
}

/** Nenhum processo chamável: o editor avulso, sem o catálogo. */
export const NO_CALLABLE_PROCESSES: CallableSource = {
  processes: [],
  readVersion: async () => ({
    kind: 'failed',
    message: 'Não foi possível ler essa versão do processo.',
  }),
};

const CallableProcessesContext = createContext<CallableSource>(
  NO_CALLABLE_PROCESSES,
);

export interface CallableProcessesProviderProps {
  readonly value: CallableSource;
  readonly children: ReactNode;
}

/** Entrega ao painel do subprocesso os outros processos do catálogo que têm versão publicada ativa. */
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
export function useCallableProcesses(): CallableSource {
  return useContext(CallableProcessesContext);
}
