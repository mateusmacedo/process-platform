import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import type { WorkspaceDetails } from '@/shared/api/access-contract';
import { succeeded } from '@/shared/api/api-result';

import {
  AdminProviders,
  accessFailure,
  DIRECTORY_DETAILS,
  fakeAccessApi,
  TAX_GROUP,
} from '../../access-test-kit';
import { WorkspaceScreen } from './workspace-screen';

vi.mock('next/navigation', () => ({
  useSearchParams: () => new URLSearchParams('id=w-1'),
  useRouter: () => ({ push: vi.fn() }),
}));

type AccessOverrides = Parameters<typeof fakeAccessApi>[0];

interface DirectoryScenario {
  readonly workspace?: WorkspaceDetails;
  readonly overrides?: AccessOverrides;
}

async function openDirectory({
  workspace = DIRECTORY_DETAILS,
  overrides = {},
}: DirectoryScenario = {}) {
  const api = fakeAccessApi({
    workspace: vi.fn(async () => succeeded(workspace)),
    ...overrides,
  });
  render(
    <AdminProviders>
      <WorkspaceScreen api={api} />
    </AdminProviders>,
  );
  fireEvent.click(await screen.findByRole('tab', { name: 'Diretório' }));
  return api;
}

const NEW_GROUP = 'Novo grupo, cargo ou unidade';

async function openDialog(buttonName: string) {
  fireEvent.click(screen.getByRole('button', { name: buttonName }));
  return screen.findByRole('dialog');
}

function clickIn(dialog: HTMLElement, name: string) {
  fireEvent.click(within(dialog).getByRole('button', { name }));
}

describe('diretório do espaço: ver', () => {
  it('mostra os grupos, cargos e unidades com as pessoas de cada um', async () => {
    await openDirectory();

    const groups = screen.getByRole('region', { name: 'Grupos' });
    const items = within(groups).getAllByRole('listitem');
    expect(items).toHaveLength(2);
    expect(items[0].textContent).toContain('Compras');
    expect(items[0].textContent).toContain('2 pessoas: Ana, bia@example.com');
    expect(items[1].textContent).toContain('1 pessoa: Ana');
    expect(
      within(screen.getByRole('region', { name: 'Cargos' })).getByText(
        'Nenhum cargo.',
      ),
    ).toBeTruthy();
    expect(
      within(screen.getByRole('region', { name: 'Unidades' })).getByText(
        'Ninguém ainda.',
      ),
    ).toBeTruthy();
  });

  it('sem nenhum agrupamento, oferece criar o primeiro a quem administra', async () => {
    await openDirectory({ workspace: { ...DIRECTORY_DETAILS, groups: [] } });

    expect(screen.getByText('Nenhum grupo, cargo ou unidade.')).toBeTruthy();
    expect(screen.getAllByRole('button', { name: NEW_GROUP })).toHaveLength(1);
    expect(screen.queryByRole('region', { name: 'Grupos' })).toBeNull();
  });

  it('sem workspace:manage, mostra o diretório sem os controles', async () => {
    await openDirectory({
      workspace: {
        ...DIRECTORY_DETAILS,
        permissions: ['members:manage', 'roles:manage'],
      },
    });

    expect(screen.getByText('Fiscal')).toBeTruthy();
    expect(
      screen.getByText(
        'Você pode ver os grupos, cargos e unidades deste espaço, mas não alterá-los.',
      ),
    ).toBeTruthy();
    expect(screen.queryByRole('button', { name: NEW_GROUP })).toBeNull();
    expect(screen.queryByRole('button', { name: /^Editar/ })).toBeNull();
    expect(screen.queryByRole('button', { name: /^Excluir/ })).toBeNull();
  });

  it('sem agrupamento nem permissão, só diz que não há nenhum', async () => {
    await openDirectory({
      workspace: { ...DIRECTORY_DETAILS, groups: [], permissions: [] },
    });

    expect(screen.getByText('Nenhum grupo, cargo ou unidade.')).toBeTruthy();
    expect(screen.queryByRole('button', { name: NEW_GROUP })).toBeNull();
  });
});

describe('diretório do espaço: criar', () => {
  it('cria a unidade com o nome sem espaços nas pontas e as pessoas marcadas', async () => {
    const api = await openDirectory();
    const dialog = await openDialog(NEW_GROUP);

    const create = within(dialog).getByRole('button', { name: 'Criar' });
    expect(create.hasAttribute('disabled')).toBe(true);
    fireEvent.change(within(dialog).getByLabelText('Tipo'), {
      target: { value: 'unit' },
    });
    fireEvent.change(within(dialog).getByLabelText('Nome'), {
      target: { value: ' Norte ' },
    });
    fireEvent.click(within(dialog).getByLabelText(/^Ana/));
    fireEvent.click(within(dialog).getByLabelText(/^bia@example\.com/));
    fireEvent.click(within(dialog).getByLabelText(/^Ana/));
    fireEvent.click(create);

    expect(await screen.findByText('Unidade "Norte" salva.')).toBeTruthy();
    expect(api.createGroup).toHaveBeenCalledWith({
      idempotencyKey: expect.any(String),
      workspaceId: 'w-1',
      kind: 'unit',
      group: { name: 'Norte', members: ['p-bia'] },
    });
    expect(api.workspace).toHaveBeenCalledTimes(2);
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(
      screen
        .getByRole('tab', { name: 'Diretório' })
        .getAttribute('aria-selected'),
    ).toBe('true');
  });

  it('distingue as pessoas pelo e-mail e marca o convite pendente', async () => {
    await openDirectory();
    const dialog = await openDialog(NEW_GROUP);

    expect(within(dialog).getByLabelText('Ana ana@example.com')).toBeTruthy();
    expect(
      within(dialog).getByLabelText('bia@example.com (convite pendente)'),
    ).toBeTruthy();
  });

  it('cria pelo Enter e não grava com o nome em branco', async () => {
    const api = await openDirectory();
    const dialog = await openDialog(NEW_GROUP);
    const name = within(dialog).getByLabelText('Nome');

    fireEvent.submit(name);
    expect(api.createGroup).not.toHaveBeenCalled();

    fireEvent.change(name, { target: { value: 'Contratos' } });
    fireEvent.submit(name);

    expect(await screen.findByText('Grupo "Contratos" salvo.')).toBeTruthy();
    expect(api.createGroup).toHaveBeenCalledWith({
      idempotencyKey: expect.any(String),
      workspaceId: 'w-1',
      kind: 'group',
      group: { name: 'Contratos', members: [] },
    });
  });

  it('mostra o nome repetido no campo, lê o espaço de novo e limpa o aviso ao mudar o nome', async () => {
    const createGroup = vi.fn(async () =>
      accessFailure(409, 'Outro agrupamento já tem o nome', 'group_name_taken'),
    );
    const api = await openDirectory({ overrides: { createGroup } });
    const dialog = await openDialog(NEW_GROUP);
    const name = within(dialog).getByLabelText('Nome');

    fireEvent.change(name, { target: { value: 'fiscal' } });
    clickIn(dialog, 'Criar');

    const problem = await within(dialog).findByRole('alert');
    expect(problem.textContent).toBe(
      'Já existe outro grupo, cargo ou unidade do mesmo tipo com esse nome.',
    );
    expect(name.getAttribute('aria-invalid')).toBe('true');
    expect(name.getAttribute('aria-describedby')).toBe(problem.id);
    expect(api.workspace).toHaveBeenCalledTimes(2);

    fireEvent.change(name, { target: { value: 'fiscal 2' } });

    expect(within(dialog).queryByRole('alert')).toBeNull();
    expect(name.getAttribute('aria-invalid')).toBeNull();
  });

  it('num espaço sem membros, aponta a aba em que se inclui gente', async () => {
    await openDirectory({
      workspace: { ...DIRECTORY_DETAILS, groups: [], members: [] },
    });
    const dialog = await openDialog(NEW_GROUP);

    expect(dialog.textContent).toContain('Inclua as pessoas na aba Membros.');
  });
});

describe('diretório do espaço: alterar', () => {
  it('abre com o nome e as pessoas de hoje e grava a lista completa', async () => {
    const api = await openDirectory();
    const dialog = await openDialog('Editar o grupo Compras');

    expect(within(dialog).queryByLabelText('Tipo')).toBeNull();
    const ana = within(dialog).getByLabelText<HTMLInputElement>(/^Ana/);
    expect(ana.checked).toBe(true);
    fireEvent.change(within(dialog).getByLabelText('Nome'), {
      target: { value: 'Suprimentos' },
    });
    fireEvent.click(ana);
    clickIn(dialog, 'Salvar alterações');

    expect(await screen.findByText('Grupo "Suprimentos" salvo.')).toBeTruthy();
    expect(api.updateGroup).toHaveBeenCalledWith({
      idempotencyKey: expect.any(String),
      workspaceId: 'w-1',
      groupId: 'g-buy',
      group: { name: 'Suprimentos', members: ['p-bia'] },
      revision: 9,
    });
  });

  it('não manda quem já saiu do espaço', async () => {
    const api = await openDirectory({
      workspace: {
        ...DIRECTORY_DETAILS,
        groups: [{ ...TAX_GROUP, members: ['p-saiu', 'p-ana'] }],
      },
    });
    const dialog = await openDialog('Editar o grupo Fiscal');

    clickIn(dialog, 'Salvar alterações');

    expect(await screen.findByText('Grupo "Fiscal" salvo.')).toBeTruthy();
    expect(api.updateGroup).toHaveBeenCalledWith({
      idempotencyKey: expect.any(String),
      workspaceId: 'w-1',
      groupId: 'g-tax',
      group: { name: 'Fiscal', members: ['p-ana'] },
      revision: 7,
    });
  });

  it('mostra a recusa do access, mantém a janela e só lê de novo se algo mudou', async () => {
    const updateGroup = vi
      .fn()
      .mockResolvedValueOnce(accessFailure(403, 'Você não tem a permissão'))
      .mockResolvedValueOnce(
        accessFailure(404, 'Agrupamento não encontrado', 'not_found'),
      );
    const api = await openDirectory({ overrides: { updateGroup } });
    const dialog = await openDialog('Editar a unidade Sul');

    clickIn(dialog, 'Salvar alterações');
    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'Você não tem a permissão',
    );
    expect(api.workspace).toHaveBeenCalledTimes(1);

    clickIn(dialog, 'Salvar alterações');
    expect(
      await within(dialog).findByText('Agrupamento não encontrado'),
    ).toBeTruthy();
    expect(api.workspace).toHaveBeenCalledTimes(2);

    clickIn(dialog, 'Cancelar');
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
  });

  it('não grava mais de 1000 pessoas num agrupamento', async () => {
    const crowd = Array.from({ length: 1001 }, (_, index) => `p-${index}`);
    await openDirectory({
      workspace: {
        ...DIRECTORY_DETAILS,
        groups: [{ ...TAX_GROUP, members: crowd }],
      },
    });
    const dialog = await openDialog('Editar o grupo Fiscal');

    expect(within(dialog).getByRole('alert').textContent).toBe(
      'Um grupo, cargo ou unidade tem até 1000 pessoas.',
    );
    expect(
      within(dialog)
        .getByRole('button', { name: 'Salvar alterações' })
        .hasAttribute('disabled'),
    ).toBe(true);
  });
});

describe('diretório do espaço: excluir', () => {
  it('exclui depois de confirmar, dizendo o que muda para as pessoas', async () => {
    const api = await openDirectory();
    const dialog = await openDialog('Excluir a unidade Sul');

    expect(dialog.textContent).toContain(
      'deixam de responder pelas tarefas indicadas a esta unidade.',
    );
    clickIn(dialog, 'Excluir unidade');

    expect(await screen.findByText('Unidade "Sul" excluída.')).toBeTruthy();
    expect(api.deleteGroup).toHaveBeenCalledWith({
      idempotencyKey: expect.any(String),
      workspaceId: 'w-1',
      groupId: 'u-south',
      revision: 8,
    });
    expect(api.workspace).toHaveBeenCalledTimes(2);
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
  });

  it('mostra a recusa, lê de novo no conflito e fecha ao cancelar', async () => {
    const deleteGroup = vi
      .fn()
      .mockResolvedValueOnce(accessFailure(403, 'Você não tem a permissão'))
      .mockResolvedValueOnce(
        accessFailure(409, 'O agrupamento mudou desde a leitura', 'conflict'),
      );
    const api = await openDirectory({ overrides: { deleteGroup } });
    const dialog = await openDialog('Excluir o grupo Fiscal');

    clickIn(dialog, 'Excluir grupo');
    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'Você não tem a permissão',
    );
    expect(api.workspace).toHaveBeenCalledTimes(1);

    clickIn(dialog, 'Excluir grupo');
    expect(
      await within(dialog).findByText('O agrupamento mudou desde a leitura'),
    ).toBeTruthy();
    expect(api.workspace).toHaveBeenCalledTimes(2);

    clickIn(dialog, 'Cancelar');
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
  });
});
