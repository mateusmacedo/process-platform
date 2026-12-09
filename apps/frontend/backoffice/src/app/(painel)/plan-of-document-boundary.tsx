'use client';

import type { ReactNode } from 'react';

import { PlanOfDocumentProvider } from '@/shared/process/plan-of-document-context';

import { planOfDocument } from './processos/version-plan';

interface PlanOfDocumentBoundaryProps {
  readonly children: ReactNode;
}

/**
 * WHY: o quadro e os processos não se importam; quem liga o compilador do editor à leitura de versão do quadro é a
 * página que está acima dos dois.
 */
export function PlanOfDocumentBoundary({
  children,
}: Readonly<PlanOfDocumentBoundaryProps>) {
  return (
    <PlanOfDocumentProvider value={planOfDocument}>
      {children}
    </PlanOfDocumentProvider>
  );
}
