'use client';

import { createContext, type ReactNode, useContext } from 'react';

import type { PlanOfDocument } from './run-view-http';

const PlanOfDocumentContext = createContext<PlanOfDocument | null>(null);

export interface PlanOfDocumentProviderProps {
  readonly value: PlanOfDocument;
  readonly children: ReactNode;
}

/**
 * Entrega às telas de dentro a função que compila o desenho de uma versão no roteiro dela. WHY: quem sabe compilar é o
 * editor de processos, e `shared` não importa de `app`.
 */
export function PlanOfDocumentProvider({
  value,
  children,
}: Readonly<PlanOfDocumentProviderProps>) {
  return (
    <PlanOfDocumentContext value={value}>{children}</PlanOfDocumentContext>
  );
}

/** A função que compila o desenho de uma versão no roteiro dela; falha sem o `PlanOfDocumentProvider`. */
export function usePlanOfDocument(): PlanOfDocument {
  const planOf = useContext(PlanOfDocumentContext);
  if (planOf === null) {
    throw new Error('usePlanOfDocument fora do PlanOfDocumentProvider.');
  }
  return planOf;
}
