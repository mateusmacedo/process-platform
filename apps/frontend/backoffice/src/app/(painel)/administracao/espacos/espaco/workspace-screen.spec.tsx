import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import { failed, succeeded } from '@/shared/api/api-result';
import { createFakeAssistanceApi } from '@/shared/api/assistance-api-fake';
import { createPanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';

import {
  AdminProviders,
  accessFailure,
  fakeAccessApi,
  LEGAL_DETAILS,
} from '../../access-test-kit';
import WorkspacePage from './page';
import { WorkspaceScreen } from './workspace-screen';

const address = vi.hoisted(() => ({ query: 'id=w-1' }));

vi.mock('next/navigation', () => ({
  useSearchParams: () => new URLSearchParams(address.query),
}));

const READ_ONLY = { ...LEGAL_DETAILS, permissions: ['boards:read'] };

function renderScreen(api = fakeAccessApi()) {
  render(
    <AdminProviders>
      <WorkspaceScreen api={api} />
    </AdminProviders>,
  );
  return api;
}

function openRolesTab() {
  fireEvent.click(screen.getByRole('tab', { name: 'Papéis' }));
}

describe('WorkspaceScreen', () => {
  afterEach(() => {
    address.query = 'id=w-1';
  });

  it('sem espaço na query, aponta o caminho de volta sem chamar o access', () => {
    address.query = '';
    const api = renderScreen();

    expect(
      screen.getByText('Nenhum espaço de trabalho foi escolhido.'),
    ).toBeTruthy();
    expect(
      screen.getByRole('link', { name: 'Voltar aos espaços de trabalho' }),
    ).toBeTruthy();
    expect(api.workspace).not.toHaveBeenCalled();
  });

  it('carrega o espaço da rota e mostra os membros com os papéis', async () => {
    const api = renderScreen();

    expect(screen.getByText('Carregando o espaço de trabalho…')).toBeTruthy();
    expect(
      await screen.findByRole('heading', { name: 'Jurídico' }),
    ).toBeTruthy();
    expect(api.workspace).toHaveBeenCalledWith('w-1');
    const table = screen.getByRole('table', { name: 'Membros de Jurídico' });
    const ana = within(table).getByText('Ana').closest('tr');
    expect(ana?.textContent).toContain('ana@example.com');
    expect(ana?.textContent).toContain('Gestor');
    const bia = within(table).getByText('bia@example.com').closest('tr');
    expect(bia?.textContent).toContain('Leitor');
    expect(
      screen
        .getByRole('tab', { name: 'Membros' })
        .getAttribute('aria-selected'),
    ).toBe('true');
  });

  it('mostra o erro com o caminho de volta e tenta de novo', async () => {
    const workspace = vi
      .fn()
      .mockResolvedValueOnce(accessFailure(404, 'Workspace não encontrado'))
      .mockResolvedValueOnce(succeeded(LEGAL_DETAILS));
    renderScreen(fakeAccessApi({ workspace }));

    expect(await screen.findByText('Workspace não encontrado')).toBeTruthy();
    expect(
      screen.getByRole('link', { name: 'Voltar aos espaços de trabalho' }),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    expect(
      await screen.findByRole('heading', { name: 'Jurídico' }),
    ).toBeTruthy();
  });

  it('sem permissão de gestão, só mostra membros e papéis', async () => {
    renderScreen(
      fakeAccessApi({ workspace: vi.fn(async () => succeeded(READ_ONLY)) }),
    );

    expect(
      await screen.findByText(
        'Você pode ver os membros deste espaço, mas não alterá-los.',
      ),
    ).toBeTruthy();
    expect(screen.queryByRole('button', { name: /Remover/ })).toBeNull();
    openRolesTab();
    expect(
      screen.getByText(
        'Você pode ver os papéis deste espaço, mas não alterá-los.',
      ),
    ).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Novo papel' })).toBeNull();
  });

  it('sem membros nem papéis, diz que estão vazios', async () => {
    const empty = { ...LEGAL_DETAILS, roles: [], members: [] };
    renderScreen(
      fakeAccessApi({ workspace: vi.fn(async () => succeeded(empty)) }),
    );

    expect(
      await screen.findByText('Ninguém participa deste espaço ainda.'),
    ).toBeTruthy();
    openRolesTab();
    expect(screen.getByText('Este espaço ainda não tem papéis.')).toBeTruthy();
  });
});

describe('WorkspaceScreen: membros', () => {
  it('busca a pessoa, escolhe os papéis e a inclui no espaço', async () => {
    const searchPeople = vi.fn(async () =>
      succeeded({
        items: [
          {
            id: 'p-caio',
            name: 'Caio',
            email: 'caio@example.com',
            active: true,
          },
        ],
        nextCursor: null,
      }),
    );
    const api = renderScreen(fakeAccessApi({ searchPeople }));
    await screen.findByRole('heading', { name: 'Jurídico' });

    fireEvent.change(
      screen.getByLabelText('Buscar pessoa por nome ou e-mail'),
      { target: { value: ' caio ' } },
    );
    fireEvent.click(screen.getByRole('button', { name: 'Buscar' }));
    const found = await screen.findByRole('list', {
      name: 'Pessoas encontradas',
    });
    fireEvent.click(within(found).getByRole('button', { name: /Caio/ }));
    const add = screen.getByRole('button', { name: 'Adicionar ao espaço' });
    expect(add.hasAttribute('disabled')).toBe(true);
    fireEvent.click(screen.getByLabelText('Leitor'));
    fireEvent.click(add);

    expect(
      await screen.findByText('Caio agora participa de Jurídico.'),
    ).toBeTruthy();
    expect(searchPeople).toHaveBeenCalledWith({
      query: 'caio',
      cursor: undefined,
    });
    expect(api.assignMember).toHaveBeenCalledWith({
      idempotencyKey: expect.any(String),
      workspaceId: 'w-1',
      personId: 'p-caio',
      roles: ['r-reader'],
      revision: 0,
    });
    expect(api.workspace).toHaveBeenCalledTimes(2);
  });

  it('avisa quando a pessoa escolhida já participa e mostra a recusa do access', async () => {
    const searchPeople = vi.fn(async () =>
      succeeded({
        items: [
          { id: 'p-ana', name: 'Ana', email: 'ana@example.com', active: true },
        ],
        nextCursor: null,
      }),
    );
    const assignMember = vi.fn(async () =>
      accessFailure(403, 'Você não pode dar um papel que não tem'),
    );
    renderScreen(fakeAccessApi({ searchPeople, assignMember }));
    await screen.findByRole('heading', { name: 'Jurídico' });

    fireEvent.change(
      screen.getByLabelText('Buscar pessoa por nome ou e-mail'),
      { target: { value: 'ana' } },
    );
    fireEvent.submit(screen.getByLabelText('Buscar pessoa por nome ou e-mail'));
    fireEvent.click(
      within(
        await screen.findByRole('list', { name: 'Pessoas encontradas' }),
      ).getByRole('button', { name: /Ana/ }),
    );
    expect(
      screen.getByText(
        'Ana já participa; os papéis marcados substituem os atuais.',
      ),
    ).toBeTruthy();
    fireEvent.click(screen.getByLabelText('Leitor'));
    fireEvent.click(
      screen.getByRole('button', { name: 'Adicionar ao espaço' }),
    );

    expect((await screen.findByRole('alert')).textContent).toBe(
      'Você não pode dar um papel que não tem',
    );
  });

  it('carrega mais resultados da busca e explica quando ninguém é encontrado', async () => {
    const searchPeople = vi
      .fn()
      .mockResolvedValueOnce(
        succeeded({
          items: [{ id: 'p-1', name: '', email: 'um@example.com' }],
          nextCursor: 'c-2',
        }),
      )
      .mockResolvedValueOnce(
        succeeded({
          items: [{ id: 'p-2', name: 'Dois', email: '' }],
          nextCursor: null,
        }),
      )
      .mockResolvedValueOnce(succeeded({ items: [], nextCursor: null }))
      .mockResolvedValueOnce(failed({ kind: 'network' }));
    renderScreen(fakeAccessApi({ searchPeople }));
    await screen.findByRole('heading', { name: 'Jurídico' });
    const input = screen.getByLabelText('Buscar pessoa por nome ou e-mail');

    fireEvent.change(input, { target: { value: 'x' } });
    fireEvent.submit(input);
    fireEvent.click(
      await screen.findByRole('button', { name: 'Carregar mais' }),
    );

    expect(await screen.findByRole('button', { name: 'Dois' })).toBeTruthy();
    expect(screen.getByRole('button', { name: 'um@example.com' })).toBeTruthy();
    expect(searchPeople).toHaveBeenLastCalledWith({
      query: 'x',
      cursor: 'c-2',
    });
    expect(screen.queryByRole('button', { name: 'Carregar mais' })).toBeNull();

    fireEvent.submit(input);
    expect(
      await screen.findByText(
        'Ninguém encontrado. A pessoa precisa ter entrado no painel ao menos uma vez.',
      ),
    ).toBeTruthy();

    fireEvent.submit(input);
    expect((await screen.findByRole('alert')).textContent).toContain(
      'Não foi possível falar com o servidor',
    );
  });

  it('não busca com o texto em branco', async () => {
    const api = renderScreen();
    await screen.findByRole('heading', { name: 'Jurídico' });

    fireEvent.submit(screen.getByLabelText('Buscar pessoa por nome ou e-mail'));

    expect(api.searchPeople).not.toHaveBeenCalled();
  });

  it('troca os papéis de um membro', async () => {
    const api = renderScreen();
    await screen.findByRole('heading', { name: 'Jurídico' });

    fireEvent.click(
      screen.getByRole('button', {
        name: 'Trocar os papéis de bia@example.com',
      }),
    );
    const dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByLabelText('Gestor'));
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Salvar papéis' }),
    );

    expect(
      await screen.findByText('Papéis de bia@example.com atualizados.'),
    ).toBeTruthy();
    expect(api.assignMember).toHaveBeenCalledWith({
      idempotencyKey: expect.any(String),
      workspaceId: 'w-1',
      personId: 'p-bia',
      roles: ['r-reader', 'r-admin'],
      revision: 6,
    });
  });

  it('não salva um membro sem papéis e mostra a recusa do access', async () => {
    const assignMember = vi.fn(async () =>
      accessFailure(400, 'O membro precisa de ao menos um papel'),
    );
    renderScreen(fakeAccessApi({ assignMember }));
    await screen.findByRole('heading', { name: 'Jurídico' });

    fireEvent.click(
      screen.getByRole('button', { name: 'Trocar os papéis de Ana' }),
    );
    const dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByLabelText('Gestor'));
    const save = within(dialog).getByRole('button', { name: 'Salvar papéis' });
    expect(save.hasAttribute('disabled')).toBe(true);
    fireEvent.click(within(dialog).getByLabelText('Leitor'));
    fireEvent.click(save);

    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'O membro precisa de ao menos um papel',
    );
  });

  it('remove um membro depois de confirmar', async () => {
    const api = renderScreen();
    await screen.findByRole('heading', { name: 'Jurídico' });

    fireEvent.click(screen.getByRole('button', { name: 'Remover Ana' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Remover' }));

    expect(
      await screen.findByText('Ana não participa mais de Jurídico.'),
    ).toBeTruthy();
    expect(api.removeMember).toHaveBeenCalledWith({
      idempotencyKey: expect.any(String),
      workspaceId: 'w-1',
      personId: 'p-ana',
      revision: 4,
    });
  });

  it('mostra a recusa ao remover e fecha ao cancelar', async () => {
    const removeMember = vi.fn(async () =>
      accessFailure(403, 'Você não pode remover quem tem mais permissões'),
    );
    const api = renderScreen(fakeAccessApi({ removeMember }));
    await screen.findByRole('heading', { name: 'Jurídico' });

    fireEvent.click(screen.getByRole('button', { name: 'Remover Ana' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Remover' }));
    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'Você não pode remover quem tem mais permissões',
    );
    fireEvent.click(within(dialog).getByRole('button', { name: 'Cancelar' }));

    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(api.workspace).toHaveBeenCalledTimes(1);
  });
});

describe('WorkspaceScreen: papéis', () => {
  it('lista os papéis com as permissões em português', async () => {
    renderScreen();
    await screen.findByRole('heading', { name: 'Jurídico' });

    openRolesTab();

    expect(screen.getByText('Ver quadros')).toBeTruthy();
    expect(
      screen.getByText('Gerenciar membros, Gerenciar papéis'),
    ).toBeTruthy();
  });

  it('cria um papel com as permissões marcadas', async () => {
    const api = renderScreen();
    await screen.findByRole('heading', { name: 'Jurídico' });
    openRolesTab();

    fireEvent.click(screen.getByRole('button', { name: 'Novo papel' }));
    const dialog = await screen.findByRole('dialog');
    const save = within(dialog).getByRole('button', { name: 'Salvar papel' });
    fireEvent.change(await within(dialog).findByLabelText('Nome do papel'), {
      target: { value: ' Auditor ' },
    });
    expect(save.hasAttribute('disabled')).toBe(true);
    fireEvent.click(within(dialog).getByLabelText('Ver quadros'));
    fireEvent.click(within(dialog).getByLabelText('Administrar o espaço'));
    fireEvent.click(within(dialog).getByLabelText('Administrar o espaço'));
    fireEvent.click(save);

    expect(await screen.findByText('Papel "Auditor" salvo.')).toBeTruthy();
    expect(api.createRole).toHaveBeenCalledWith({
      idempotencyKey: expect.any(String),
      workspaceId: 'w-1',
      role: { name: 'Auditor', permissions: ['boards:read'] },
    });
  });

  it('edita um papel existente e mostra a recusa do access', async () => {
    const updateRole = vi.fn(async () =>
      accessFailure(403, 'Você não pode conceder uma permissão que não tem'),
    );
    renderScreen(fakeAccessApi({ updateRole }));
    await screen.findByRole('heading', { name: 'Jurídico' });
    openRolesTab();

    fireEvent.click(
      screen.getByRole('button', { name: 'Editar o papel Leitor' }),
    );
    const dialog = await screen.findByRole('dialog');
    expect(
      (within(dialog).getByLabelText('Ver quadros') as HTMLInputElement)
        .checked,
    ).toBe(true);
    fireEvent.click(within(dialog).getByLabelText('Gerenciar papéis'));
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Salvar papel' }),
    );

    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'Você não pode conceder uma permissão que não tem',
    );
    expect(updateRole).toHaveBeenCalledWith({
      idempotencyKey: expect.any(String),
      workspaceId: 'w-1',
      roleId: 'r-reader',
      role: { name: 'Leitor', permissions: ['boards:read', 'roles:manage'] },
      revision: 2,
    });
  });

  it('mostra a recusa do último papel que administra papéis ao editá-lo', async () => {
    const updateRole = vi.fn(async () =>
      accessFailure(
        409,
        'Este é o último papel que administra papéis neste espaço',
        'last_admin_role',
      ),
    );
    const api = renderScreen(fakeAccessApi({ updateRole }));
    await screen.findByRole('heading', { name: 'Jurídico' });
    openRolesTab();

    fireEvent.click(
      screen.getByRole('button', { name: 'Editar o papel Gestor' }),
    );
    const dialog = await screen.findByRole('dialog');
    fireEvent.click(await within(dialog).findByLabelText('Gerenciar papéis'));
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Salvar papel' }),
    );

    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'Este é o último papel que administra papéis neste espaço',
    );
    expect(updateRole).toHaveBeenCalledWith({
      idempotencyKey: expect.any(String),
      workspaceId: 'w-1',
      roleId: 'r-admin',
      role: { name: 'Gestor', permissions: ['members:manage'] },
      revision: 3,
    });
    expect(screen.getByRole('dialog')).toBeTruthy();
    expect(api.workspace).toHaveBeenCalledTimes(1);
  });

  it('salva a edição de um papel', async () => {
    const api = renderScreen();
    await screen.findByRole('heading', { name: 'Jurídico' });
    openRolesTab();

    fireEvent.click(
      screen.getByRole('button', { name: 'Editar o papel Leitor' }),
    );
    const dialog = await screen.findByRole('dialog');
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Salvar papel' }),
    );

    expect(await screen.findByText('Papel "Leitor" salvo.')).toBeTruthy();
    expect(api.workspace).toHaveBeenCalledTimes(2);
  });

  it('mostra o código da permissão que ainda não tem nome e o erro do catálogo', async () => {
    const permissions = vi
      .fn()
      .mockResolvedValueOnce(failed({ kind: 'server', status: 502 }))
      .mockResolvedValueOnce(succeeded(['reports:read']));
    renderScreen(fakeAccessApi({ permissions }));
    await screen.findByRole('heading', { name: 'Jurídico' });
    openRolesTab();

    fireEvent.click(screen.getByRole('button', { name: 'Novo papel' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.click(
      await within(dialog).findByRole('button', { name: 'Tentar de novo' }),
    );

    expect(await within(dialog).findByLabelText('reports:read')).toBeTruthy();
  });
});

describe('WorkspacePage', () => {
  it('põe a tela do espaço no cartão da página', () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(() => new Promise<Response>(() => undefined)),
    );

    render(
      <AdminProviders>
        <WorkspacePage />
      </AdminProviders>,
    );

    expect(screen.getByText('Carregando o espaço de trabalho…')).toBeTruthy();
    vi.unstubAllGlobals();
  });
});

describe('WorkspaceScreen e a operação assistida', () => {
  function renderWith(permissions: readonly string[]) {
    const assistance = createFakeAssistanceApi();
    const readSettings = vi.spyOn(assistance, 'readSettings');
    const api = fakeAccessApi({
      workspace: async () => succeeded({ ...LEGAL_DETAILS, permissions }),
    });
    render(
      <AdminProviders>
        <PanelApiProvider value={{ ...createPanelApi(), assistance }}>
          <WorkspaceScreen api={api} />
        </PanelApiProvider>
      </AdminProviders>,
    );
    return { readSettings };
  }

  it('mostra o cartão a quem administra o espaço', async () => {
    const { readSettings } = renderWith(['workspace:manage']);

    expect(
      await screen.findByRole('region', { name: 'Operação assistida' }),
    ).toBeTruthy();
    expect(readSettings).toHaveBeenCalledWith({ workspaceId: 'w-1' });
  });

  it('não mostra o cartão nem pede a configuração sem a permissão', async () => {
    const { readSettings } = renderWith(['boards:read']);

    await screen.findByRole('heading', { name: 'Jurídico' });

    expect(
      screen.queryByRole('region', { name: 'Operação assistida' }),
    ).toBeNull();
    expect(readSettings).not.toHaveBeenCalled();
  });
});
