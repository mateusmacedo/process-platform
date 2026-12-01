'use client';

import type { ReactNode } from 'react';

import { ToastProvider } from '@/shared/ui/toast';

import { BffSessionProvider } from './bff-session-provider';

export interface AppProvidersProps {
  readonly children: ReactNode;
}

/**
 * Provedores do app inteiro, dentro e fora do painel (como na tela de entrar).
 *
 * NOTE: a sessão vem sempre do BFF; não há acesso ao painel sem login (rule `login-required`).
 */
export function AppProviders({ children }: Readonly<AppProvidersProps>) {
  return (
    <BffSessionProvider>
      <ToastProvider>{children}</ToastProvider>
    </BffSessionProvider>
  );
}
