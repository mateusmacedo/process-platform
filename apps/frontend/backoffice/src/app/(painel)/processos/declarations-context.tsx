import { createContext, type ReactNode, useContext } from 'react';

import { type Declarations, EMPTY_DECLARATIONS } from './model/declarations';

const DeclarationsContext = createContext<Declarations>(EMPTY_DECLARATIONS);

export interface DeclarationsProviderProps {
  /** Ausente no documento que não declara nada. */
  readonly value: Declarations | undefined;
  readonly children: ReactNode;
}

/** Entrega ao canvas, às propriedades e ao diagrama da execução as definições do processo, como os erros. */
export function DeclarationsProvider({
  value,
  children,
}: Readonly<DeclarationsProviderProps>) {
  return (
    <DeclarationsContext value={value ?? EMPTY_DECLARATIONS}>
      {children}
    </DeclarationsContext>
  );
}

export function useDeclarations(): Declarations {
  return useContext(DeclarationsContext);
}
