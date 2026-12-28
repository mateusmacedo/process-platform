'use client';

import { useSearchParams } from 'next/navigation';
import { type ReactNode, Suspense } from 'react';

import { useAppConfig } from '@/core/config/app-config-context';
import type { SignInApi } from '@/shared/api/sign-in-api';
import { useIsClient } from '@/shared/hooks/use-is-client';
import { LoadingState } from '@/shared/ui/states';

import { loadPage } from './navigation';
import { PasswordSignInForm } from './password-sign-in-form';
import { defaultSignInApi } from './sign-in-api-default';

/** Guarda a altura do título enquanto o nome do painel não chega. */
const BLANK_LINE = '\u00a0';

export interface SignInCardProps {
  readonly api?: SignInApi;
  readonly navigate?: (url: string) => void;
}

/**
 * O formulário de entrar.
 *
 * WHY: ele só aparece com a página ativa. O campo preenchido no HTML do servidor, por quem digita rápido ou pelo
 * gerenciador de senhas, fica cheio na tela e vazio no envio, porque o React ainda não ouvia a digitação.
 */
export function SignInCard({
  api = defaultSignInApi,
  navigate = loadPage,
}: Readonly<SignInCardProps>) {
  const parameters = useSearchParams();
  const returnTo = parameters.get('returnTo');
  const isClient = useIsClient();

  return (
    <SignInFrame>
      <p className="text-body-secondary">
        Entre com a sua conta para usar o painel.
      </p>
      {isClient ? (
        <PasswordSignInForm api={api} navigate={navigate} returnTo={returnTo} />
      ) : (
        <LoadingState label="Carregando…" />
      )}
    </SignInFrame>
  );
}

function PanelName() {
  const { appName } = useAppConfig();
  return appName;
}

export interface SignInFrameProps {
  readonly children: ReactNode;
  /** O nome do passo, abaixo do nome do painel. */
  readonly step?: string;
}

export function SignInFrame({ children, step }: Readonly<SignInFrameProps>) {
  return (
    <main className="min-vh-100 d-flex align-items-center justify-content-center bg-body-tertiary">
      <div className="card" style={{ maxWidth: '24rem', width: '100%' }}>
        <div className="card-body text-center p-4">
          <h1 className="h4">
            <Suspense fallback={BLANK_LINE}>
              <PanelName />
            </Suspense>
          </h1>
          {step !== undefined && <h2 className="h5 mb-3">{step}</h2>}
          {children}
        </div>
      </div>
    </main>
  );
}
