import { render, renderHook, screen } from '@testing-library/react';
import type { ReactNode } from 'react';

import type { Session } from './session';
import {
  SessionProvider,
  useOptionalSession,
  useSession,
} from './session-context';

interface WrapperProps {
  readonly children: ReactNode;
}

function Probe() {
  useSession();
  return <p>dentro</p>;
}

const READY_SESSION: Session = {
  status: 'ready',
  user: { displayName: 'Ana' },
  permissions: new Set(),
  reload: () => undefined,
};

describe('SessionProvider', () => {
  it('entrega a sessão passada em value', () => {
    const session: Session = {
      status: 'loading',
      user: null,
      permissions: new Set(['quotes:read']),
      reload: () => undefined,
    };

    const { result } = renderHook(() => useSession(), {
      wrapper: ({ children }: WrapperProps) => (
        <SessionProvider value={session}>{children}</SessionProvider>
      ),
    });

    expect(result.current).toBe(session);
  });
});

describe('useSession', () => {
  it('falha fora do SessionProvider', () => {
    vi.spyOn(console, 'error').mockImplementation(() => undefined);

    expect(() => render(<Probe />)).toThrow(
      'useSession precisa estar dentro do SessionProvider.',
    );
    expect(screen.queryByText('dentro')).toBeNull();

    vi.restoreAllMocks();
  });

  it('a sessão opcional devolve a sessão dentro do provedor e nada fora dele', () => {
    const inside = renderHook(() => useOptionalSession(), {
      wrapper: ({ children }: WrapperProps) => (
        <SessionProvider value={READY_SESSION}>{children}</SessionProvider>
      ),
    });
    expect(inside.result.current?.user?.displayName).toBe('Ana');

    const outside = renderHook(() => useOptionalSession());
    expect(outside.result.current).toBeNull();
  });
});
