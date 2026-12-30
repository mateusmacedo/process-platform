import {
  act,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';
import { Activity, type ReactNode } from 'react';

import type { Session, WorkspaceAccess } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import {
  type SwitchGuard,
  SwitchGuardProvider,
  useSwitchGuard,
} from '@/core/session/switch-guards';

import { WorkspaceDialog } from './workspace-dialog';

const navigation = vi.hoisted(() => ({ push: vi.fn() }));

vi.mock('next/navigation', () => ({
  usePathname: () => '/quadro',
  useRouter: () => ({ push: navigation.push }),
}));

function workspace(id: string, name: string): WorkspaceAccess {
  return { id, name, permissions: [] };
}

const SALES = workspace('w-v', 'Vendas');
const LEGAL = workspace('w-j', 'Jurídico');
const WATER = workspace('w-a', 'Águas');

const SAVE_AND_SWITCH = { name: 'Salvar e trocar' };

function sessionOf(overrides: Partial<Session> = {}): Session {
  return {
    status: 'ready',
    user: { displayName: 'Ana' },
    permissions: new Set(),
    workspaces: [SALES, LEGAL, WATER],
    activeWorkspace: SALES,
    reload: () => undefined,
    ...overrides,
  };
}

interface GuardedProps {
  readonly guard: SwitchGuard;
}

function Guarded({ guard }: Readonly<GuardedProps>) {
  useSwitchGuard(guard);
  return null;
}

interface Setup {
  readonly session?: Session;
  readonly screens?: ReactNode;
  readonly onClose?: () => void;
}

function renderDialog({ session, screens, onClose }: Setup = {}) {
  return render(
    <SessionProvider value={session ?? sessionOf()}>
      <SwitchGuardProvider>
        {screens}
        <WorkspaceDialog onClose={onClose ?? (() => undefined)} />
      </SwitchGuardProvider>
    </SessionProvider>,
  );
}

function search(text: string): void {
  fireEvent.change(screen.getByLabelText('Buscar espaço de trabalho'), {
    target: { value: text },
  });
}

function listed(): readonly (string | null)[] {
  const list = screen.getByRole('list', { name: 'Espaços de trabalho' });
  return within(list)
    .getAllByRole('button')
    .map((item) => item.textContent);
}

function choose(name: string): void {
  const list = screen.getByRole('list', { name: 'Espaços de trabalho' });
  fireEvent.click(within(list).getByRole('button', { name }));
}

function press(name: string): void {
  fireEvent.click(screen.getByRole('button', { name }));
}

describe('WorkspaceDialog', () => {
  beforeEach(() => {
    navigation.push.mockReset();
    window.history.replaceState(null, '', '/quadro?quadro=b-1&espaco=w-v');
  });

  afterEach(() => window.history.replaceState(null, '', '/'));

  it('lista os espaços pelo nome e marca o que está em uso', () => {
    renderDialog();

    expect(
      screen.getByRole('dialog', { name: 'Trocar de espaço' }),
    ).toBeTruthy();
    expect(listed()).toEqual(['Águas', 'Jurídico', 'VendasEm uso']);
    const current = screen.getByRole('button', { name: /Vendas/ });
    expect(current.getAttribute('aria-current')).toBe('true');
  });

  it('com os últimos usados na sessão, mostra-os no topo', () => {
    renderDialog({
      session: sessionOf({ recentWorkspaceIds: ['w-j', 'w-v'] }),
    });

    expect(listed()).toEqual(['Jurídico', 'VendasEm uso', 'Águas']);
  });

  it('encontra pelo nome sem acento e avisa quando nada casa', () => {
    renderDialog();

    search('aguas');
    expect(listed()).toEqual(['Águas']);

    search('zzz');
    expect(screen.getByText('Nada encontrado.')).toBeTruthy();
    expect(
      screen.queryByRole('list', { name: 'Espaços de trabalho' }),
    ).toBeNull();
  });

  it('com muitos espaços, a busca chega ao que está no fim da lista', () => {
    const many = Array.from({ length: 300 }, (_, index) =>
      workspace(`w-${index}`, `Cliente ${String(index).padStart(3, '0')}`),
    );
    renderDialog({
      session: sessionOf({ workspaces: many, activeWorkspace: many[0] }),
    });

    search('cliente 299');

    expect(listed()).toEqual(['Cliente 299']);
  });

  it('ao abrir, leva o foco à busca', async () => {
    renderDialog();

    await waitFor(() =>
      expect(document.activeElement).toBe(
        screen.getByLabelText('Buscar espaço de trabalho'),
      ),
    );
  });

  it('Escape pede o fechamento sem navegar', async () => {
    const onClose = vi.fn();
    renderDialog({ onClose });

    fireEvent.keyDown(screen.getByRole('dialog'), { key: 'Escape' });

    await waitFor(() => expect(onClose).toHaveBeenCalled());
    expect(navigation.push).not.toHaveBeenCalled();
  });

  it('escolher outro espaço leva à raiz da seção nele e fecha', () => {
    const onClose = vi.fn();
    renderDialog({ onClose });

    choose('Jurídico');

    expect(navigation.push.mock.calls).toEqual([['/quadro?espaco=w-j']]);
    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it('escolher o que o endereço já mostra só fecha', () => {
    const onClose = vi.fn();
    renderDialog({ onClose });

    choose('VendasEm uso');

    expect(navigation.push).not.toHaveBeenCalled();
    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it('escolher o em uso num endereço de outro espaço navega até ele', () => {
    window.history.replaceState(null, '', '/quadro?espaco=w-alheio');
    renderDialog();

    choose('VendasEm uso');

    expect(navigation.push.mock.calls).toEqual([['/quadro?espaco=w-v']]);
  });
});

describe('WorkspaceDialog com alterações não salvas', () => {
  beforeEach(() => {
    navigation.push.mockReset();
    window.history.replaceState(null, '', '/quadro?espaco=w-v');
  });

  afterEach(() => window.history.replaceState(null, '', '/'));

  function askToSwitch(guards: readonly SwitchGuard[], onClose = vi.fn()) {
    renderDialog({
      onClose,
      screens: guards.map((guard, index) => (
        // biome-ignore lint/suspicious/noArrayIndexKey: a posição é a identidade da tela neste teste
        <Guarded guard={guard} key={index} />
      )),
    });
    choose('Jurídico');
    return onClose;
  }

  it('pergunta antes de navegar', () => {
    askToSwitch([{ hasChanges: true, save: async () => true }]);

    expect(
      screen.getByRole('dialog', { name: 'Alterações não salvas' }),
    ).toBeTruthy();
    expect(navigation.push).not.toHaveBeenCalled();
  });

  it('Cancelar fecha sem navegar nem gravar', () => {
    const save = vi.fn(async () => true);
    const onClose = askToSwitch([{ hasChanges: true, save }]);

    press('Cancelar');

    expect(onClose).toHaveBeenCalledTimes(1);
    expect(navigation.push).not.toHaveBeenCalled();
    expect(save).not.toHaveBeenCalled();
  });

  it('Trocar sem salvar navega sem gravar', () => {
    const save = vi.fn(async () => true);
    askToSwitch([{ hasChanges: true, save }]);

    press('Trocar sem salvar');

    expect(navigation.push.mock.calls).toEqual([['/quadro?espaco=w-j']]);
    expect(save).not.toHaveBeenCalled();
  });

  it('Salvar e trocar espera a gravação antes de navegar', async () => {
    let finish: (saved: boolean) => void = () => undefined;
    const save = () =>
      new Promise<boolean>((resolve) => {
        finish = resolve;
      });
    askToSwitch([{ hasChanges: true, save }]);

    press('Salvar e trocar');
    expect(navigation.push).not.toHaveBeenCalled();
    expect(
      screen.getByRole('button', { name: 'Cancelar' }).hasAttribute('disabled'),
    ).toBe(true);
    await act(async () => finish(true));

    expect(navigation.push.mock.calls).toEqual([['/quadro?espaco=w-j']]);
  });

  it('se a gravação falha, avisa e continua no espaço', async () => {
    askToSwitch([{ hasChanges: true, save: async () => false }]);

    await act(async () => press('Salvar e trocar'));

    expect(
      screen.getByText(
        'Não foi possível salvar. Tente de novo ou troque sem salvar.',
      ),
    ).toBeTruthy();
    expect(navigation.push).not.toHaveBeenCalled();
  });

  it('quando uma tela pendente não sabe gravar, não oferece salvar', () => {
    askToSwitch([
      { hasChanges: true, save: async () => true },
      { hasChanges: true },
    ]);

    expect(screen.queryByRole('button', SAVE_AND_SWITCH)).toBeNull();
    expect(
      screen.getByRole('button', { name: 'Trocar sem salvar' }),
    ).toBeTruthy();
  });

  it('pergunta também pelo rascunho de uma tela escondida', () => {
    renderDialog({
      screens: (
        <Activity mode="hidden">
          <Guarded guard={{ hasChanges: true }} />
        </Activity>
      ),
    });

    choose('Jurídico');

    expect(
      screen.getByRole('dialog', { name: 'Alterações não salvas' }),
    ).toBeTruthy();
    expect(navigation.push).not.toHaveBeenCalled();
  });
});

describe('WorkspaceDialog para leitor de tela', () => {
  function liveText(): string {
    const regions = screen
      .getByRole('dialog')
      .querySelectorAll('[aria-live], [role="status"]');
    return Array.from(regions, (region) => region.textContent).join(' ');
  }

  it('o botão de fechar tem nome em português', () => {
    renderDialog();

    const dialog = screen.getByRole('dialog');

    expect(within(dialog).getByRole('button', { name: 'Fechar' })).toBeTruthy();
    expect(within(dialog).queryByRole('button', { name: 'Close' })).toBeNull();
  });

  it('a lista tem um item contável por espaço', () => {
    renderDialog();

    const list = screen.getByRole('list', { name: 'Espaços de trabalho' });

    expect(within(list).getAllByRole('listitem')).toHaveLength(3);
    for (const child of Array.from(list.children)) {
      expect(child.tagName).toBe('LI');
    }
  });

  it('a busca anuncia a contagem, sem reler os nomes', () => {
    renderDialog();

    search('a');

    expect(liveText()).toMatch(/\d/);
    expect(liveText()).not.toMatch(/Vendas|Jurídico|Águas/);
  });
});
