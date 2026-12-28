'use client';

import { useSearchParams } from 'next/navigation';
import { type ReactNode, Suspense } from 'react';

import { useAppConfig } from '@/core/config/app-config-context';
import { signInRouteUrl } from '@/core/session/session-routes';
import type { SignInApi } from '@/shared/api/sign-in-api';

import { loadPage } from './navigation';
import { PasswordSignInForm } from './password-sign-in-form';
import { defaultSignInApi } from './sign-in-api-default';
import { SignInOptionsGate } from './sign-in-options';

/** Motivos que o BFF manda em `?erro=` quando o login não se conclui. */
const FAILURE_MESSAGES: Readonly<Record<string, string>> = {
  indisponivel:
    'Não foi possível falar com o serviço de login. Tente de novo em instantes.',
  invalido: 'O login não pôde ser concluído. Tente de novo.',
  negado: 'O acesso foi negado pelo provedor de login.',
};

/** Guarda a altura do título enquanto o nome do painel não chega. */
const BLANK_LINE = '\u00a0';

function failureMessage(reason: string | null): string | null {
  if (reason === null) {
    return null;
  }
  return FAILURE_MESSAGES[reason] ?? FAILURE_MESSAGES.invalido;
}

export interface SignInCardProps {
  readonly api?: SignInApi;
  readonly navigate?: (url: string) => void;
}

export function SignInCard({
  api = defaultSignInApi,
  navigate = loadPage,
}: Readonly<SignInCardProps>) {
  const parameters = useSearchParams();
  const failure = failureMessage(parameters.get('erro'));
  const returnTo = parameters.get('returnTo');

  return (
    <SignInFrame>
      <p className="text-body-secondary">
        Entre com a sua conta para usar o painel.
      </p>
      {failure && (
        <div className="alert alert-danger" role="alert">
          {failure}
        </div>
      )}
      <SignInOptionsGate api={api}>
        {({ mode }) =>
          mode === 'panel' ? (
            <PasswordSignInForm
              api={api}
              navigate={navigate}
              returnTo={returnTo}
            />
          ) : (
            <ProviderSignInLink returnTo={returnTo} />
          )
        }
      </SignInOptionsGate>
    </SignInFrame>
  );
}

export interface ProviderSignInLinkProps {
  readonly returnTo: string | null;
}

/** A entrada pela página do provedor de identidade, que passa pelo BFF. */
export function ProviderSignInLink({
  returnTo,
}: Readonly<ProviderSignInLinkProps>) {
  return (
    <a className="btn btn-primary" href={signInRouteUrl(returnTo)}>
      Entrar
    </a>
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
