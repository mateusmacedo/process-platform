'use client';

import { type ReactNode, useCallback, useEffect, useState } from 'react';

import type { ApiResult } from '@/shared/api/api-result';
import type { SignInApi } from '@/shared/api/sign-in-api';
import type { SignInOptions } from '@/shared/api/sign-in-contract';
import { signInErrorMessage } from '@/shared/api/sign-in-errors';
import { ErrorState, LoadingState } from '@/shared/ui/states';

export interface SignInOptionsGateProps {
  readonly api: SignInApi;
  readonly children: (options: SignInOptions) => ReactNode;
}

/** Lê a regra da senha antes de mostrar o passo que pede uma senha nova. */
export function SignInOptionsGate({
  api,
  children,
}: Readonly<SignInOptionsGateProps>) {
  const [result, setResult] = useState<ApiResult<SignInOptions> | null>(null);

  const read = useCallback(() => {
    void api.options().then(setResult);
  }, [api]);

  useEffect(read, [read]);

  const retry = useCallback(() => {
    setResult(null);
    read();
  }, [read]);

  if (result === null) {
    return <LoadingState label="Carregando…" />;
  }
  if (!result.ok) {
    return (
      <ErrorState message={signInErrorMessage(result.error)} onRetry={retry} />
    );
  }
  return children(result.value);
}
