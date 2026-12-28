import type { Metadata } from 'next';
import { Suspense } from 'react';

import { SignInCard } from './sign-in-card';

export const metadata: Metadata = { title: 'Entrar' };

/**
 * Destino de quem não está logado, fora do grupo do painel: sem menu nem cabeçalho.
 *
 * WHY: o cartão lê a query (`erro` e `returnTo`), que é dado da requisição, e o nome do painel, que é do ambiente; com
 * Cache Components, ele fica dentro de `Suspense` para a casca da página continuar estática.
 */
export default function SignInPage() {
  return (
    <Suspense fallback={null}>
      <SignInCard />
    </Suspense>
  );
}
