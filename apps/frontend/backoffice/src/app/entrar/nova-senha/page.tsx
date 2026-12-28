import type { Metadata } from 'next';
import { Suspense } from 'react';

import { NewPasswordCard } from './new-password-card';

export const metadata: Metadata = { title: 'Definir a senha nova' };

/** WHY: o cartão lê o `returnTo` da query; com Cache Components, ele fica dentro de `Suspense`. */
export default function NewPasswordPage() {
  return (
    <Suspense fallback={null}>
      <NewPasswordCard />
    </Suspense>
  );
}
