import { createContext, type ReactNode, useContext } from 'react';

import type { ProcessEdge } from '../process-graph';

const ReconnectingEdgeContext = createContext<ProcessEdge | null>(null);

export interface ReconnectingEdgeProviderProps {
  readonly value: ProcessEdge | null;
  readonly children: ReactNode;
}

/**
 * Entrega aos blocos e à linha arrastada a conexão cuja ponta está sendo movida. WHY: o React Flow só diz de que ponto
 * de ligação o arraste parte, e é a conexão que diz por qual saída ela sai e onde a outra ponta está presa.
 */
export function ReconnectingEdgeProvider({
  value,
  children,
}: Readonly<ReconnectingEdgeProviderProps>) {
  return (
    <ReconnectingEdgeContext value={value}>{children}</ReconnectingEdgeContext>
  );
}

/** A conexão que está mudando de ponta; `null` fora disso, inclusive no arraste de uma conexão nova. */
export function useReconnectingEdge(): ProcessEdge | null {
  return useContext(ReconnectingEdgeContext);
}
