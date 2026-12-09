import type { ReactNode } from 'react';

import { DefaultLayout } from '@/layout/default-layout';

import { PlanOfDocumentBoundary } from './plan-of-document-boundary';

interface PainelLayoutProps {
  readonly children: ReactNode;
}

/** Toda página dentro de `(painel)` ganha o menu lateral, o cabeçalho e o rodapé. */
export default function PainelLayout({
  children,
}: Readonly<PainelLayoutProps>) {
  return (
    <PlanOfDocumentBoundary>
      <DefaultLayout>{children}</DefaultLayout>
    </PlanOfDocumentBoundary>
  );
}
