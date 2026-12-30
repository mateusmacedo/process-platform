import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { useState } from 'react';

import { installHistoryPosition } from '@/core/session/history-position';
import type { Session, WorkspaceAccess } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import {
  SwitchGuardProvider,
  useSwitchGuard,
} from '@/core/session/switch-guards';

import { HistorySwitchGuard } from './history-switch-guard';
import { WorkspaceDialog } from './workspace-dialog';

vi.mock('next/navigation', () => ({
  usePathname: () => '/quadro',
  useRouter: () => ({ push: vi.fn() }),
}));

function workspace(id: string, name: string): WorkspaceAccess {
  return { id, name, permissions: [] };
}

const SALES = workspace('w-v', 'Vendas');
const LEGAL = workspace('w-j', 'Jurídico');

const SESSION: Session = {
  status: 'ready',
  user: { displayName: 'Ana' },
  permissions: new Set(),
  workspaces: [SALES, LEGAL],
  activeWorkspace: SALES,
  reload: () => undefined,
};

interface DraftProps {
  readonly hasChanges?: boolean;
  readonly save?: () => Promise<boolean>;
}

function Draft({ hasChanges = true, save }: Readonly<DraftProps>) {
  useSwitchGuard({ hasChanges, save });
  return null;
}

interface MenuDialogProps {
  readonly open: boolean;
}

function MenuDialog({ open }: Readonly<MenuDialogProps>) {
  const [visible, setVisible] = useState(open);
  if (!visible) {
    return null;
  }
  return <WorkspaceDialog onClose={() => setVisible(false)} />;
}

function renderGuard({ open }: Readonly<MenuDialogProps>) {
  return render(
    <SessionProvider value={SESSION}>
      <SwitchGuardProvider>
        <Draft />
        <HistorySwitchGuard />
        <MenuDialog open={open} />
      </SwitchGuardProvider>
    </SessionProvider>,
  );
}

function renderHistory(draft: DraftProps = {}) {
  return render(
    <SessionProvider value={SESSION}>
      <SwitchGuardProvider>
        <Draft {...draft} />
        <HistorySwitchGuard />
      </SwitchGuardProvider>
    </SessionProvider>,
  );
}

async function goBackAndArrive(address: string): Promise<void> {
  window.history.back();
  await waitFor(() => expect(currentAddress()).toBe(address));
}

function currentAddress(): string {
  return `${window.location.pathname}${window.location.search}`;
}

function answer(button: string): void {
  fireEvent.click(screen.getByRole('button', { name: button }));
}

async function goBackAndReturn(): Promise<void> {
  const go = vi.spyOn(window.history, 'go');
  window.history.back();
  await waitFor(() => expect(go).toHaveBeenCalledWith(1));
  await waitFor(() => expect(window.location.search).toBe('?espaco=w-v'));
  go.mockRestore();
}

describe('HistorySwitchGuard com um diálogo de troca aberto', () => {
  let uninstall: () => void;

  beforeEach(() => {
    window.history.replaceState({ __NA: true }, '', '/quadro?espaco=w-j');
    uninstall = installHistoryPosition();
    window.history.pushState({ __NA: true }, '', '/quadro?espaco=w-v');
  });

  afterEach(() => uninstall());

  it('desfaz o voltar com o diálogo do menu aberto, sem abrir outro, e volta a perguntar depois de fechado', async () => {
    renderGuard({ open: true });
    const dialog = screen.getByRole('dialog');

    await goBackAndReturn();

    expect(screen.getAllByRole('dialog')).toEqual([dialog]);
    expect(dialog.textContent).toContain('Trocar de espaço');

    fireEvent.click(screen.getByRole('button', { name: 'Fechar' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    await goBackAndReturn();

    expect(screen.getAllByRole('dialog')).toHaveLength(1);
    expect(screen.getByRole('dialog').textContent).toContain(
      'Alterações não salvas',
    );
  });

  it('mantém a mesma pergunta quando a pessoa volta outra vez', async () => {
    renderGuard({ open: false });
    await goBackAndReturn();
    const dialog = screen.getByRole('dialog');
    const cancel = screen.getByRole('button', { name: 'Cancelar' });
    cancel.focus();

    await goBackAndReturn();

    expect(screen.getAllByRole('dialog')).toEqual([dialog]);
    expect(document.activeElement).toBe(cancel);
  });
});

describe('HistorySwitchGuard com o voltar do navegador', () => {
  let uninstall: () => void;

  beforeEach(() => {
    window.history.replaceState({ __NA: true }, '', '/quadro?espaco=w-j');
    uninstall = installHistoryPosition();
    window.history.pushState({ __NA: true }, '', '/quadro?espaco=w-v');
  });

  afterEach(() => {
    uninstall();
    vi.restoreAllMocks();
  });

  it('sem alteração pendente, deixa trocar sem perguntar', async () => {
    renderHistory({ hasChanges: false });

    await goBackAndArrive('/quadro?espaco=w-j');

    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('com rascunho, não pergunta quando o destino é do mesmo espaço', async () => {
    window.history.pushState({ __NA: true }, '', '/processos?espaco=w-v');
    renderHistory();

    await goBackAndArrive('/quadro?espaco=w-v');

    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('com rascunho, não pergunta quando o destino não pede espaço', async () => {
    window.history.pushState({ __NA: true }, '', '/perfil');
    window.history.pushState({ __NA: true }, '', '/quadro?espaco=w-v');
    renderHistory();

    await goBackAndArrive('/perfil');

    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('Cancelar mantém a tela e o endereço, e o voltar seguinte pergunta de novo', async () => {
    renderHistory();
    await goBackAndReturn();
    const go = vi.spyOn(window.history, 'go');

    answer('Cancelar');

    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(currentAddress()).toBe('/quadro?espaco=w-v');
    expect(go).not.toHaveBeenCalled();
    go.mockRestore();

    await goBackAndReturn();
    expect(screen.getByRole('dialog').textContent).toContain(
      'Alterações não salvas',
    );
  });

  it('Trocar sem salvar retoma o voltar, sem perguntar outra vez', async () => {
    const save = vi.fn(async () => true);
    renderHistory({ save });
    await goBackAndReturn();

    answer('Trocar sem salvar');

    await waitFor(() => expect(currentAddress()).toBe('/quadro?espaco=w-j'));
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(save).not.toHaveBeenCalled();
  });

  it('Salvar e trocar grava e depois retoma o voltar', async () => {
    const save = vi.fn(async () => true);
    renderHistory({ save });
    await goBackAndReturn();

    answer('Salvar e trocar');

    await waitFor(() => expect(currentAddress()).toBe('/quadro?espaco=w-j'));
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(save).toHaveBeenCalledTimes(1);
  });

  it('quando a gravação falha, fica na tela com o aviso e sem retomar', async () => {
    renderHistory({ save: async () => false });
    await goBackAndReturn();
    const go = vi.spyOn(window.history, 'go');

    answer('Salvar e trocar');

    expect((await screen.findByRole('alert')).textContent).toContain(
      'Não foi possível salvar',
    );
    expect(currentAddress()).toBe('/quadro?espaco=w-v');
    expect(go).not.toHaveBeenCalled();
    expect(screen.getByRole('dialog')).toBeTruthy();
  });
});
