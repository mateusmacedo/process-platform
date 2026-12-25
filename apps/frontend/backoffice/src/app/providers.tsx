'use client';

import type { ReactNode } from 'react';

import { useSession } from '@/core/session/session-context';
import { ToastProvider } from '@/shared/ui/toast';

import { BffSessionProvider } from './bff-session-provider';
import { ClientEventsListener } from './client-events-listener';

export interface AppProvidersProps {
  readonly children: ReactNode;
}

// WHY: o BFF só aceita o relato de quem está logado; sem sessão, como na tela de entrar, não há a quem contar.
function SignedInClientEvents() {
  const { user, activeWorkspace } = useSession();
  if (user === null) {
    return null;
  }
  return <ClientEventsListener workspaceId={activeWorkspace?.id} />;
}

/**
 * Provedores do app inteiro, dentro e fora do painel (como na tela de entrar).
 *
 * NOTE: a sessão vem sempre do BFF; não há acesso ao painel sem login (rule `login-required`).
 */
export function AppProviders({ children }: Readonly<AppProvidersProps>) {
  return (
    <BffSessionProvider>
      <SignedInClientEvents />
      <ToastProvider>{children}</ToastProvider>
    </BffSessionProvider>
  );
}
