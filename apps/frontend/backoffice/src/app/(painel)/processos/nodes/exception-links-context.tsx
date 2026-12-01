import { createContext, type ReactNode, useContext } from 'react';

import type { ExceptionLink } from '../model/exceptions';

type ExceptionLinks = ReadonlyMap<string, ExceptionLink>;

const NO_LINKS: ExceptionLinks = new Map();

const ExceptionLinksContext = createContext<ExceptionLinks>(NO_LINKS);

export interface ExceptionLinksProviderProps {
  readonly value: ExceptionLinks;
  readonly children: ReactNode;
}

/** Entrega a cada Evento de exceção a etapa a que ele está presa, calculada do grafo, sem guardar dado derivado nele. */
export function ExceptionLinksProvider({
  value,
  children,
}: Readonly<ExceptionLinksProviderProps>) {
  return (
    <ExceptionLinksContext value={value}>{children}</ExceptionLinksContext>
  );
}

/** A ligação da exceção com a etapa dona; `undefined` para a exceção solta, fora de qualquer etapa. */
export function useExceptionLink(nodeId: string): ExceptionLink | undefined {
  return useContext(ExceptionLinksContext).get(nodeId);
}
