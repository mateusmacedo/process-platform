'use client';

import type { ReactNode } from 'react';

import { appConfig } from '@/core/config/app-config';
import { SessionProvider } from '@/core/session/session-context';
import { ToastProvider } from '@/shared/ui/toast';

import { BffSessionProvider } from './bff-session-provider';

export interface AppProvidersProps {
  readonly children: ReactNode;
}

/**
 * Provedores do app inteiro, dentro e fora do painel (como na tela de entrar).
 *
 * NOTE: com `NEXT_PUBLIC_SESSION=bff`, a sessão vem do BFF; sem a variável, vale a sessão fixa do `SessionProvider`.
 */
export function AppProviders({ children }: Readonly<AppProvidersProps>) {
  const Session =
    appConfig.sessionSource === 'bff' ? BffSessionProvider : SessionProvider;
  return (
    <Session>
      <ToastProvider>{children}</ToastProvider>
    </Session>
  );
}
