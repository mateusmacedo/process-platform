import { render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { SessionProvider } from '@/core/session/session-context';
import { succeeded } from '@/shared/api/api-result';
import { fakeAutomationApi } from '@/shared/api/automation-api-fake';
import { fakeBindingApi } from '@/shared/api/binding-api-fake';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  TEST_WORKSPACE_ID,
  testSession,
} from '@/shared/process/process-providers-test-kit';
import { ToastProvider } from '@/shared/ui/toast';

import { AutomationsScreen } from './automations-screen';
import { fakeBoardDetails } from './automations-test-kit';

const navigation = vi.hoisted(() => ({ search: '', replace: vi.fn() }));

vi.mock('next/navigation', () => ({
  useSearchParams: () => new URLSearchParams(navigation.search),
  useRouter: () => ({ replace: navigation.replace }),
}));

interface ScreenParams {
  readonly permissions: readonly string[] | null;
  readonly search: string;
  readonly boards?: readonly { readonly id: string }[];
}

function renderScreen({
  permissions,
  search,
  boards = [{ id: 'board-1' }],
}: ScreenParams) {
  navigation.search = search;
  navigation.replace.mockClear();
  const api = {
    board: {
      viewBoard: async () => succeeded(fakeBoardDetails()),
      listBoards: async () => succeeded({ items: boards, nextCursor: null }),
    },
    automations: fakeAutomationApi([]),
    bindings: fakeBindingApi(),
  } as unknown as PanelApi;
  const content = (
    <PanelApiProvider value={api}>
      <ToastProvider>
        <AutomationsScreen />
      </ToastProvider>
    </PanelApiProvider>
  );
  if (permissions === null) {
    render(content);
    return;
  }
  render(
    <SessionProvider value={testSession(TEST_WORKSPACE_ID, permissions)}>
      {content}
    </SessionProvider>,
  );
}

describe('AutomationsScreen', () => {
  beforeEach(() => {
    navigation.search = '';
  });

  it('pede um espaço de trabalho quando não há sessão ativa', () => {
    renderScreen({ permissions: null, search: '?quadro=board-1' });

    expect(
      screen.getByText('Escolha um espaço de trabalho para ver as automações.'),
    ).toBeTruthy();
  });

  it('não mostra as automações a quem não tem boards:read', () => {
    renderScreen({
      permissions: ['workspace:manage'],
      search: '?quadro=board-1',
    });

    expect(
      screen.getByText(
        'Você não tem permissão para ver as automações deste quadro.',
      ),
    ).toBeTruthy();
  });

  it('abre o primeiro quadro do espaço quando o endereço não pede nenhum', async () => {
    renderScreen({
      permissions: ['boards:read', 'boards:update'],
      search: '',
      boards: [{ id: 'board-7' }, { id: 'board-8' }],
    });

    await waitFor(() =>
      expect(navigation.replace).toHaveBeenCalledWith(
        '/quadro/automacoes?quadro=board-7&espaco=w-1',
      ),
    );
  });

  it('diz quando o espaço ainda não tem quadro', async () => {
    renderScreen({ permissions: ['boards:read'], search: '', boards: [] });

    expect(
      await screen.findByText('Este espaço de trabalho ainda não tem quadros.'),
    ).toBeTruthy();
    expect(navigation.replace).not.toHaveBeenCalled();
  });

  it('mostra as automações do quadro pedido pelo endereço', async () => {
    renderScreen({
      permissions: ['boards:read', 'boards:update'],
      search: '?quadro=board-1',
    });

    expect(
      await screen.findByText('Nenhuma automação neste quadro.'),
    ).toBeTruthy();
  });
});
