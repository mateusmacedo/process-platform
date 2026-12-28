'use client';

import { useEffect, useRef } from 'react';

/** A recusa de um passo: quem a mostra a troca a cada tentativa, para o foco voltar a ela. */
export interface FormFailure {
  readonly message: string;
  /** O endereço do login, quando a saída é tentar entrar com a senha nova. */
  readonly signInHref?: string;
}

export interface FormErrorProps {
  readonly failure: FormFailure | null;
}

/** O erro do formulário, anunciado pelo leitor de tela e com o foco. */
export function FormError({ failure }: Readonly<FormErrorProps>) {
  const ref = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (failure !== null) {
      ref.current?.focus();
    }
  }, [failure]);
  if (failure === null) {
    return null;
  }
  return (
    <div
      className="alert alert-danger text-start"
      ref={ref}
      role="alert"
      tabIndex={-1}
    >
      {failure.message}
      {failure.signInHref !== undefined && (
        <>
          {' '}
          <a className="alert-link" href={failure.signInHref}>
            Ir para o login
          </a>
        </>
      )}
    </div>
  );
}
