'use client';

import { createContext, type ReactNode, useContext } from 'react';

import type { Session } from './session';

const SessionContext = createContext<Session | null>(null);

/** NOTE: não existe sessão sem login; quem fornece `value` em produção é o `BffSessionProvider`. */
export interface SessionProviderProps {
  readonly value: Session;
  readonly children: ReactNode;
}

export function SessionProvider({
  value,
  children,
}: Readonly<SessionProviderProps>) {
  return <SessionContext value={value}>{children}</SessionContext>;
}

/** A sessão, ou `null` fora do `SessionProvider`, para quem funciona também sem ela. */
export function useOptionalSession(): Session | null {
  return useContext(SessionContext);
}

export function useSession(): Session {
  const session = useContext(SessionContext);
  if (!session) {
    throw new Error('useSession precisa estar dentro do SessionProvider.');
  }
  return session;
}
