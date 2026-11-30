'use client';

import { useSearchParams } from 'next/navigation';
import type { ReactNode } from 'react';

import { appConfig } from '@/core/config/app-config';
import { signInRouteUrl } from '@/core/session/session-routes';

/** Motivos que o BFF manda em `?erro=` quando o login não se conclui. */
const FAILURE_MESSAGES: Readonly<Record<string, string>> = {
  indisponivel:
    'Não foi possível falar com o serviço de login. Tente de novo em instantes.',
  invalido: 'O login não pôde ser concluído. Tente de novo.',
  negado: 'O acesso foi negado pelo provedor de login.',
};

function failureMessage(reason: string | null): string | null {
  if (reason === null) {
    return null;
  }
  return FAILURE_MESSAGES[reason] ?? FAILURE_MESSAGES.invalido;
}

export function SignInCard() {
  const parameters = useSearchParams();
  const failure = failureMessage(parameters.get('erro'));

  if (appConfig.sessionSource !== 'bff') {
    return (
      <SignInFrame>
        <p className="text-body-secondary">Este ambiente não usa login.</p>
        <a className="btn btn-primary" href="/">
          Ir para o painel
        </a>
      </SignInFrame>
    );
  }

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
      <a
        className="btn btn-primary"
        href={signInRouteUrl(parameters.get('returnTo'))}
      >
        Entrar
      </a>
    </SignInFrame>
  );
}

interface SignInFrameProps {
  readonly children: ReactNode;
}

function SignInFrame({ children }: Readonly<SignInFrameProps>) {
  return (
    <main className="min-vh-100 d-flex align-items-center justify-content-center bg-body-tertiary">
      <div className="card" style={{ maxWidth: '24rem', width: '100%' }}>
        <div className="card-body text-center p-4">
          <h1 className="h4">{appConfig.appName}</h1>
          {children}
        </div>
      </div>
    </main>
  );
}
