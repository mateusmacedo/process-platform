'use client';

import { type ReactNode, Suspense } from 'react';

import type { AppConfig } from '@/core/config/app-config';
import {
  AppConfigProvider,
  useAppConfig,
} from '@/core/config/app-config-context';
import { useSession } from '@/core/session/session-context';
import { ToastProvider } from '@/shared/ui/toast';

import { BffSessionProvider } from './bff-session-provider';
import { ClientEventsListener } from './client-events-listener';
import { WebVitalsReporter } from './web-vitals-reporter';

export interface AppProvidersProps {
  readonly config: Promise<AppConfig>;
  readonly children: ReactNode;
}

// WHY: o BFF só aceita o relato de quem está logado; sem sessão, como na tela de entrar, não há a quem contar.
function SignedInClientEvents() {
  const { appVersion } = useAppConfig();
  const { user, activeWorkspace } = useSession();
  if (user === null) {
    return null;
  }
  return (
    <ClientEventsListener
      appVersion={appVersion}
      workspaceId={activeWorkspace?.id}
    />
  );
}

/**
 * Provedores do app inteiro, dentro e fora do painel (como na tela de entrar).
 *
 * NOTE: a sessão vem sempre do BFF; não há acesso ao painel sem login (rule `login-required`).
 */
export function AppProviders({
  config,
  children,
}: Readonly<AppProvidersProps>) {
  return (
    <AppConfigProvider config={config}>
      <BffSessionProvider>
        <WebVitalsReporter />
        <Suspense fallback={null}>
          <SignedInClientEvents />
        </Suspense>
        <ToastProvider>{children}</ToastProvider>
      </BffSessionProvider>
    </AppConfigProvider>
  );
}
