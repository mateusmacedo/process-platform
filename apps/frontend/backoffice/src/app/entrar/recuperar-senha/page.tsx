import type { Metadata } from 'next';

import { RecoverPasswordCard } from './recover-password-card';

export const metadata: Metadata = { title: 'Recuperar a senha' };

export default function RecoverPasswordPage() {
  return <RecoverPasswordCard />;
}
