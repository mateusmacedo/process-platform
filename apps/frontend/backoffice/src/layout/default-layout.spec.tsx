import { fireEvent, render, screen } from '@testing-library/react';
import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';

import { SessionGate } from './default-layout';

const navigation = vi.hoisted(() => ({
  pathname: '/',
  router: { replace: vi.fn() },
}));

vi.mock('next/navigation', () => ({
  usePathname: () => navigation.pathname,
  useRouter: () => navigation.router,
}));

const WORKSPACE = { id: 'w-1', name: 'Jurídico', permissions: [] };

function renderGate(session: Partial<Session>) {
  const value: Session = {
    status: 'ready',
    user: null,
    permissions: new Set(),
    reload: () => undefined,
    ...session,
  };
  render(
    <SessionProvider value={value}>
      <SessionGate>
        <p>Conteúdo da página</p>
      </SessionGate>
    </SessionProvider>,
  );
}

describe('SessionGate', () => {
  beforeEach(() => {
    navigation.pathname = '/';
    navigation.router.replace.mockClear();
  });

  it('mostra a página quando a sessão está pronta', () => {
    renderGate({ status: 'ready' });

    expect(screen.getByText('Conteúdo da página')).toBeTruthy();
    expect(navigation.router.replace).not.toHaveBeenCalled();
  });

  it('leva para a página sem acesso quem não tem workspace, sem mostrar a página pedida', () => {
    renderGate({ workspaces: [] });

    expect(navigation.router.replace).toHaveBeenCalledWith('/sem-acesso');
    expect(screen.getByRole('status').textContent).toContain(
      'Carregando suas permissões…',
    );
    expect(screen.queryByText('Conteúdo da página')).toBeNull();
  });

  it('na página sem acesso, mostra a página a quem não tem workspace', () => {
    navigation.pathname = '/sem-acesso';

    renderGate({ workspaces: [] });

    expect(screen.getByText('Conteúdo da página')).toBeTruthy();
    expect(navigation.router.replace).not.toHaveBeenCalled();
  });

  it('deixa no painel quem administra a plataforma sem workspace', () => {
    renderGate({ workspaces: [], platformAdmin: true });

    expect(screen.getByText('Conteúdo da página')).toBeTruthy();
    expect(navigation.router.replace).not.toHaveBeenCalled();
  });

  it('mostra a página a quem participa de um workspace', () => {
    renderGate({
      workspaces: [{ id: 'w-1', name: 'Jurídico', permissions: [] }],
    });

    expect(screen.getByText('Conteúdo da página')).toBeTruthy();
    expect(navigation.router.replace).not.toHaveBeenCalled();
  });

  it('mostra o quadro a quem tem boards:read no workspace ativo', () => {
    navigation.pathname = '/quadro';

    renderGate({
      permissions: new Set(['boards:read']),
      workspaces: [WORKSPACE],
    });

    expect(screen.getByText('Conteúdo da página')).toBeTruthy();
    expect(navigation.router.replace).not.toHaveBeenCalled();
  });

  it('leva para a página sem acesso quem abre o quadro sem boards:read, sem mostrar a página pedida', () => {
    navigation.pathname = '/quadro';

    renderGate({
      permissions: new Set(['tasks:read']),
      workspaces: [WORKSPACE],
    });

    expect(navigation.router.replace).toHaveBeenCalledWith('/sem-acesso');
    expect(screen.getByRole('status').textContent).toContain(
      'Carregando suas permissões…',
    );
    expect(screen.queryByText('Conteúdo da página')).toBeNull();
  });

  it('abre o quadro a quem administra a plataforma, mesmo sem boards:read', () => {
    navigation.pathname = '/quadro';

    renderGate({ platformAdmin: true, workspaces: [WORKSPACE] });

    expect(screen.getByText('Conteúdo da página')).toBeTruthy();
    expect(navigation.router.replace).not.toHaveBeenCalled();
  });

  const ROUTE_BARRIERS = [
    ['/quadro', 'boards:read'],
    ['/processos', 'processes:read'],
    ['/processos/execucao', 'executions:read'],
    ['/processos/tarefas', 'tasks:read'],
    ['/processos/intervencoes', 'executions:read'],
    ['/administracao/conexoes', 'workspace:manage'],
    ['/administracao/parceiros', 'workspace:manage'],
  ] as const;

  it.each(ROUTE_BARRIERS)(
    'abre %s a quem tem %s no workspace ativo',
    (pathname, permission) => {
      navigation.pathname = pathname;

      renderGate({
        permissions: new Set([permission]),
        workspaces: [WORKSPACE],
      });

      expect(screen.getByText('Conteúdo da página')).toBeTruthy();
      expect(navigation.router.replace).not.toHaveBeenCalled();
    },
  );

  it.each(ROUTE_BARRIERS)(
    'leva %s para a página sem acesso quem não tem %s',
    (pathname) => {
      navigation.pathname = pathname;

      renderGate({
        permissions: new Set(['members:manage']),
        workspaces: [WORKSPACE],
      });

      expect(navigation.router.replace).toHaveBeenCalledWith('/sem-acesso');
      expect(screen.queryByText('Conteúdo da página')).toBeNull();
    },
  );

  it.each(['/', '/administracao/espacos'])(
    'abre %s a qualquer sessão com workspace, sem permissão do catálogo',
    (pathname) => {
      navigation.pathname = pathname;

      renderGate({ permissions: new Set(), workspaces: [WORKSPACE] });

      expect(screen.getByText('Conteúdo da página')).toBeTruthy();
      expect(navigation.router.replace).not.toHaveBeenCalled();
    },
  );

  it('não confere a permissão da rota enquanto a sessão carrega', () => {
    navigation.pathname = '/quadro';

    renderGate({ status: 'loading' });

    expect(navigation.router.replace).not.toHaveBeenCalled();
  });

  it('mostra o carregamento no lugar da página', () => {
    renderGate({ status: 'loading' });

    expect(screen.getByRole('status').textContent).toContain(
      'Carregando suas permissões…',
    );
    expect(screen.queryByText('Conteúdo da página')).toBeNull();
  });

  it('mostra o erro da sessão com o texto seguro e recarrega ao tentar de novo', () => {
    const reload = vi.fn();
    renderGate({
      status: 'error',
      error: 'O serviço de permissões está fora do ar.',
      reload,
    });

    expect(screen.getByRole('alert').textContent).toContain(
      'O serviço de permissões está fora do ar.',
    );

    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    expect(reload).toHaveBeenCalledTimes(1);
  });

  it('na sessão expirada com signIn, oferece "Entrar de novo"', () => {
    const signIn = vi.fn();
    const reload = vi.fn();
    renderGate({ status: 'expired', signIn, reload });

    fireEvent.click(screen.getByRole('button', { name: 'Entrar de novo' }));

    expect(signIn).toHaveBeenCalledTimes(1);
    expect(reload).not.toHaveBeenCalled();
  });

  it('na sessão expirada sem signIn, oferece "Recarregar"', () => {
    const reload = vi.fn();
    renderGate({ status: 'expired', reload });

    expect(screen.queryByRole('button', { name: 'Entrar de novo' })).toBeNull();

    fireEvent.click(screen.getByRole('button', { name: 'Recarregar' }));

    expect(reload).toHaveBeenCalledTimes(1);
  });

  it('na sessão expirada, mostra o texto de sessão expirada', () => {
    renderGate({ status: 'expired' });

    expect(screen.getByRole('alert').textContent).toContain(
      'Sua sessão expirou. Entre de novo para continuar.',
    );
  });

  it('falha em vez de liberar a página quando o estado não tem tela', () => {
    vi.spyOn(console, 'error').mockImplementation(() => undefined);

    expect(() =>
      renderGate({ status: 'suspensa' as Session['status'] }),
    ).toThrow('Estado de sessão sem tela: suspensa');

    vi.restoreAllMocks();
  });
});
