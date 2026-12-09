import {
  fireEvent,
  renderHook,
  screen,
  waitFor,
  within,
} from '@testing-library/react';
import type { ReactNode } from 'react';

import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import { fakeProcessApi } from '@/shared/api/process-api-fake';

import { useProcessPermissions } from './process-permissions';
import { mockReactFlow } from './react-flow-test-setup';
import {
  button,
  PUBLISHED_NAME,
  processSelect,
  renderWorkspace,
  twoProcesses,
} from './workspace-test-kit';

mockReactFlow();

afterEach(() => {
  window.history.replaceState(null, '', '/');
});

function openMenu(processName: string) {
  fireEvent.click(button(`Ações do processo ${processName}`));
}

function present(name: string | RegExp): boolean {
  return screen.queryByRole('button', { name }) !== null;
}

function menuEntry(name: string): boolean {
  return screen.queryByText(name) !== null;
}

describe('ProcessWorkspace: permissões de processo', () => {
  it('com só a leitura, não oferece criar, duplicar, renomear, descrever, arquivar nem publicar', async () => {
    await renderWorkspace({ permissions: ['processes:read'] });
    openMenu('Meu processo');

    expect(present('Novo processo')).toBe(false);
    expect(menuEntry('Duplicar processo')).toBe(false);
    expect(menuEntry('Renomear processo')).toBe(false);
    expect(menuEntry('Editar descrição')).toBe(false);
    expect(menuEntry('Arquivar processo')).toBe(false);
    expect(menuEntry('Arquivados (0)')).toBe(true);
    expect(present('Publicar versão')).toBe(false);
    expect(present(/^Versões \(/)).toBe(true);
  });

  it('com processes:create, cria e duplica, mas não renomeia nem arquiva', async () => {
    await renderWorkspace({ permissions: ['processes:create'] });
    openMenu('Meu processo');

    expect(present('Novo processo')).toBe(true);
    expect(menuEntry('Duplicar processo')).toBe(true);
    expect(menuEntry('Renomear processo')).toBe(false);
    expect(menuEntry('Editar descrição')).toBe(false);
    expect(menuEntry('Arquivar processo')).toBe(false);
    expect(present('Publicar versão')).toBe(false);
  });

  it('com processes:update, renomeia, descreve e arquiva, mas não cria nem duplica', async () => {
    await renderWorkspace({ permissions: ['processes:update'] });
    openMenu('Meu processo');

    expect(menuEntry('Renomear processo')).toBe(true);
    expect(menuEntry('Editar descrição')).toBe(true);
    expect(menuEntry('Arquivar processo')).toBe(true);
    expect(present('Novo processo')).toBe(false);
    expect(menuEntry('Duplicar processo')).toBe(false);
    expect(present('Publicar versão')).toBe(false);
  });

  it('com processes:publish, publica', async () => {
    await renderWorkspace({ permissions: ['processes:publish'] });

    expect(present('Publicar versão')).toBe(true);
    expect(present('Novo processo')).toBe(false);
  });

  it('com todas as permissões, oferece tudo', async () => {
    await renderWorkspace();
    openMenu('Meu processo');

    expect(present('Novo processo')).toBe(true);
    expect(menuEntry('Duplicar processo')).toBe(true);
    expect(menuEntry('Renomear processo')).toBe(true);
    expect(menuEntry('Arquivar processo')).toBe(true);
    expect(present('Publicar versão')).toBe(true);
  });

  it('restaura um arquivado só com processes:update', async () => {
    const seeds = [...twoProcesses(), { name: 'Velho', archived: true }];
    await renderWorkspace({
      api: fakeProcessApi(seeds),
      permissions: ['processes:read'],
    });
    openMenu('Meu processo');
    fireEvent.click(screen.getByText('Arquivados (1)'));
    const archived = await screen.findByRole('dialog', {
      name: 'Processos arquivados',
    });

    expect(within(archived).getByText('Velho')).toBeTruthy();
    expect(
      within(archived).queryByRole('button', { name: /^Restaurar/ }),
    ).toBeNull();
  });

  it('mostra o Restaurar a quem tem processes:update', async () => {
    const seeds = [...twoProcesses(), { name: 'Velho', archived: true }];
    await renderWorkspace({
      api: fakeProcessApi(seeds),
      permissions: ['processes:update'],
    });
    openMenu('Meu processo');
    fireEvent.click(screen.getByText('Arquivados (1)'));
    const archived = await screen.findByRole('dialog', {
      name: 'Processos arquivados',
    });

    expect(
      within(archived).getByRole('button', { name: 'Restaurar Velho' }),
    ).toBeTruthy();
  });

  it('com só a leitura, o editor não grava: sem "Salvar rascunho", com o aviso', async () => {
    await renderWorkspace({ permissions: ['processes:read'] });

    expect(present('Salvar rascunho')).toBe(false);
    expect(
      screen.getByText(
        'Você só pode ler este processo: o que mudar aqui não é gravado.',
      ),
    ).toBeTruthy();
  });

  it('com processes:update, oferece "Salvar rascunho" e não avisa que só lê', async () => {
    await renderWorkspace({ permissions: ['processes:update'] });

    expect(present('Salvar rascunho')).toBe(true);
    expect(screen.queryByText(/Você só pode ler este processo/)).toBeNull();
  });

  it('com só a leitura, troca de processo sem pedir para salvar o que não pode ser gravado', async () => {
    await renderWorkspace({ permissions: ['processes:read'] });
    fireEvent.click(button('Inserir Temporizador'));

    fireEvent.change(processSelect(), { target: { value: 'p-2' } });

    await waitFor(() => expect(processSelect().value).toBe('p-2'));
    expect(
      screen.queryByRole('dialog', { name: 'Alterações não salvas' }),
    ).toBeNull();
  });

  it('abre a versão como rascunho só com processes:update', async () => {
    await renderWorkspace({
      lastActive: 'p-2',
      permissions: ['processes:read'],
    });
    fireEvent.click(button('Versões (1)'));
    const versions = await screen.findByRole('dialog', {
      name: `Versões de ${PUBLISHED_NAME}`,
    });
    await within(versions).findByText('Versão 1');

    expect(
      within(versions).queryByRole('button', {
        name: 'Abrir a versão 1 como rascunho',
      }),
    ).toBeNull();
  });

  it('mostra "Abrir como rascunho" a quem tem processes:update', async () => {
    await renderWorkspace({
      lastActive: 'p-2',
      permissions: ['processes:read', 'processes:update'],
    });
    fireEvent.click(button('Versões (1)'));
    const versions = await screen.findByRole('dialog', {
      name: `Versões de ${PUBLISHED_NAME}`,
    });

    expect(
      await within(versions).findByRole('button', {
        name: 'Abrir a versão 1 como rascunho',
      }),
    ).toBeTruthy();
  });

  it('desativa versão só com processes:publish', async () => {
    await renderWorkspace({
      lastActive: 'p-2',
      permissions: ['processes:read', 'processes:update'],
    });
    fireEvent.click(button('Versões (1)'));
    const versions = await screen.findByRole('dialog', {
      name: `Versões de ${PUBLISHED_NAME}`,
    });
    await within(versions).findByText('Versão 1');

    expect(
      within(versions).queryByRole('button', { name: 'Desativar a versão 1' }),
    ).toBeNull();
  });
});

function sessionOf(overrides: Partial<Session>): Session {
  return {
    status: 'ready',
    user: { displayName: 'Ana' },
    permissions: new Set(),
    reload: () => undefined,
    ...overrides,
  };
}

function permissionsFor(session: Session | null) {
  if (session === null) {
    return renderHook(() => useProcessPermissions()).result.current;
  }
  const wrapper = ({ children }: { readonly children: ReactNode }) => (
    <SessionProvider value={session}>{children}</SessionProvider>
  );
  return renderHook(() => useProcessPermissions(), { wrapper }).result.current;
}

describe('useProcessPermissions', () => {
  it('lê da sessão cada permissão de processo', () => {
    expect(
      permissionsFor(sessionOf({ permissions: new Set(['processes:create']) })),
    ).toEqual({ create: true, update: false, publish: false });
    expect(
      permissionsFor(
        sessionOf({
          permissions: new Set(['processes:update', 'processes:publish']),
        }),
      ),
    ).toEqual({ create: false, update: true, publish: true });
  });

  it('libera tudo a quem administra a plataforma', () => {
    expect(permissionsFor(sessionOf({ platformAdmin: true }))).toEqual({
      create: true,
      update: true,
      publish: true,
    });
  });

  it('não libera nada sem sessão', () => {
    expect(permissionsFor(null)).toEqual({
      create: false,
      update: false,
      publish: false,
    });
  });
});
