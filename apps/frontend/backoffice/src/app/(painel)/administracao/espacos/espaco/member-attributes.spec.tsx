import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import type {
  MemberAttributes,
  WorkspaceDetails,
} from '@/shared/api/access-contract';
import { succeeded } from '@/shared/api/api-result';

import {
  AdminProviders,
  accessFailure,
  DIRECTORY_DETAILS,
  fakeAccessApi,
} from '../../access-test-kit';
import { WorkspaceScreen } from './workspace-screen';

vi.mock('next/navigation', () => ({
  useSearchParams: () => new URLSearchParams('id=w-1'),
  useRouter: () => ({ push: vi.fn() }),
}));

interface MembersScenario {
  readonly workspace?: WorkspaceDetails;
  readonly overrides?: Parameters<typeof fakeAccessApi>[0];
}

async function openMembers({
  workspace = DIRECTORY_DETAILS,
  overrides = {},
}: MembersScenario = {}) {
  const api = fakeAccessApi({
    workspace: vi.fn(async () => succeeded(workspace)),
    ...overrides,
  });
  render(
    <AdminProviders>
      <WorkspaceScreen api={api} />
    </AdminProviders>,
  );
  await screen.findByRole('table', { name: 'Membros de Jurídico' });
  return api;
}

async function openAttributesOf(name: string) {
  fireEvent.click(
    screen.getByRole('button', { name: `Editar os atributos de ${name}` }),
  );
  return screen.findByRole('dialog', { name: `Atributos de ${name}` });
}

function withAnaAttributes(attributes: MemberAttributes): WorkspaceDetails {
  return {
    ...DIRECTORY_DETAILS,
    members: DIRECTORY_DETAILS.members.map((member) =>
      member.personId === 'p-ana' ? { ...member, attributes } : member,
    ),
  };
}

function fill(dialog: HTMLElement, label: string, value: string) {
  fireEvent.change(within(dialog).getByLabelText(label), {
    target: { value },
  });
}

function clickIn(dialog: HTMLElement, name: string) {
  fireEvent.click(within(dialog).getByRole('button', { name }));
}

describe('atributos do membro: na lista', () => {
  it('mostra os atributos na linha de quem os tem e só os papéis na dos outros', async () => {
    await openMembers();

    const ana = screen.getByRole('list', { name: 'Atributos de Ana' });
    expect(within(ana).getByText('regiao: Sul')).toBeTruthy();
    expect(
      screen.queryByRole('list', { name: 'Atributos de bia@example.com' }),
    ).toBeNull();
  });

  it('não oferece editar os atributos a quem não tem workspace:manage', async () => {
    await openMembers({
      workspace: { ...DIRECTORY_DETAILS, permissions: ['members:manage'] },
    });

    expect(screen.queryByRole('button', { name: /atributos/ })).toBeNull();
    expect(screen.getByRole('button', { name: 'Remover Ana' })).toBeTruthy();
  });

  it('com workspace:manage e sem members:manage, só os atributos mudam', async () => {
    await openMembers({
      workspace: { ...DIRECTORY_DETAILS, permissions: ['workspace:manage'] },
    });

    expect(
      screen.getByText(/^Você pode mudar os atributos dos membros/),
    ).toBeTruthy();
    expect(
      screen.getByRole('button', { name: 'Editar os atributos de Ana' }),
    ).toBeTruthy();
    expect(screen.queryByRole('button', { name: /^Remover/ })).toBeNull();
    expect(screen.queryByRole('button', { name: /^Trocar/ })).toBeNull();
  });
});

describe('atributos do membro: editar', () => {
  it('muda, inclui e remove, e grava todos de uma vez', async () => {
    const api = await openMembers({
      workspace: withAnaAttributes({ filial: 'Centro', regiao: 'Sul' }),
    });
    const dialog = await openAttributesOf('Ana');

    clickIn(dialog, 'Remover o atributo 1');
    fill(dialog, 'Valor do atributo 1', 'Norte');
    clickIn(dialog, 'Adicionar atributo');
    fill(dialog, 'Chave do atributo 2', 'turno');
    fill(dialog, 'Valor do atributo 2', ' manhã ');
    clickIn(dialog, 'Salvar atributos');

    expect(
      await screen.findByText('Atributos de Ana atualizados.'),
    ).toBeTruthy();
    expect(api.changeMemberAttributes).toHaveBeenCalledWith({
      idempotencyKey: expect.any(String),
      workspaceId: 'w-1',
      personId: 'p-ana',
      attributes: { regiao: 'Norte', turno: 'manhã' },
      revision: 4,
    });
    expect(api.workspace).toHaveBeenCalledTimes(2);
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
  });

  it('sem atributos, diz que não há nenhum e aceita gravar vazio pelo Enter', async () => {
    const api = await openMembers();
    const dialog = await openAttributesOf('Ana');

    clickIn(dialog, 'Remover o atributo 1');
    fireEvent.submit(within(dialog).getByText('Nenhum atributo.'));

    expect(
      await screen.findByText('Atributos de Ana atualizados.'),
    ).toBeTruthy();
    expect(api.changeMemberAttributes).toHaveBeenCalledWith({
      idempotencyKey: expect.any(String),
      workspaceId: 'w-1',
      personId: 'p-ana',
      attributes: {},
      revision: 4,
    });
  });

  it('leva o foco para a chave nova ao incluir e para o botão de incluir ao remover', async () => {
    await openMembers();
    const dialog = await openAttributesOf('Ana');

    clickIn(dialog, 'Adicionar atributo');
    expect(document.activeElement).toBe(
      within(dialog).getByLabelText('Chave do atributo 2'),
    );

    clickIn(dialog, 'Remover o atributo 2');
    expect(document.activeElement).toBe(
      within(dialog).getByRole('button', { name: 'Adicionar atributo' }),
    );
  });

  it('aponta a chave e o valor recusados só depois de tentar gravar', async () => {
    const api = await openMembers();
    const dialog = await openAttributesOf('Ana');
    clickIn(dialog, 'Adicionar atributo');
    fill(dialog, 'Chave do atributo 2', 'regiao');
    const key = within(dialog).getByLabelText('Chave do atributo 2');
    const value = within(dialog).getByLabelText('Valor do atributo 2');

    expect(key.getAttribute('aria-invalid')).toBeNull();
    clickIn(dialog, 'Salvar atributos');

    expect(api.changeMemberAttributes).not.toHaveBeenCalled();
    expect(key.getAttribute('aria-invalid')).toBe('true');
    const keyProblem = key.getAttribute('aria-describedby') ?? '';
    expect(document.getElementById(keyProblem)?.textContent).toBe(
      'Esta chave já está em outro atributo.',
    );
    const valueProblem = value.getAttribute('aria-describedby') ?? '';
    expect(document.getElementById(valueProblem)?.textContent).toBe(
      'Informe o valor.',
    );
  });

  it('não passa de 20 atributos', async () => {
    const attributes: Record<string, string> = {};
    for (let index = 1; index <= 20; index += 1) {
      attributes[`chave_${index}`] = 'x';
    }
    await openMembers({ workspace: withAnaAttributes(attributes) });
    const dialog = await openAttributesOf('Ana');

    expect(
      within(dialog)
        .getByRole('button', { name: 'Adicionar atributo' })
        .hasAttribute('disabled'),
    ).toBe(true);
    expect(
      within(dialog).getByText('Um membro tem até 20 atributos.'),
    ).toBeTruthy();
  });

  it('mostra a recusa do access e lê o espaço de novo só no conflito', async () => {
    const changeMemberAttributes = vi
      .fn()
      .mockResolvedValueOnce(accessFailure(400, 'A chave não vale'))
      .mockResolvedValueOnce(
        accessFailure(409, 'O membro mudou desde a leitura', 'conflict'),
      );
    const api = await openMembers({ overrides: { changeMemberAttributes } });
    const dialog = await openAttributesOf('Ana');

    clickIn(dialog, 'Salvar atributos');
    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'A chave não vale',
    );
    expect(api.workspace).toHaveBeenCalledTimes(1);

    clickIn(dialog, 'Salvar atributos');
    expect(
      await within(dialog).findByText('O membro mudou desde a leitura'),
    ).toBeTruthy();
    expect(api.workspace).toHaveBeenCalledTimes(2);
  });
});

describe('remover um membro que está no diretório', () => {
  it('avisa que a pessoa também sai dos grupos, cargos e unidades', async () => {
    await openMembers();

    fireEvent.click(screen.getByRole('button', { name: 'Remover Ana' }));

    expect((await screen.findByRole('dialog')).textContent).toContain(
      'A pessoa também sai dos grupos, cargos e unidades em que está.',
    );
  });

  it('no conflito, mostra a mensagem e lê o espaço de novo', async () => {
    const removeMember = vi.fn(async () =>
      accessFailure(409, 'O membro mudou desde a leitura', 'conflict'),
    );
    const api = await openMembers({ overrides: { removeMember } });
    fireEvent.click(screen.getByRole('button', { name: 'Remover Ana' }));
    const dialog = await screen.findByRole('dialog');

    clickIn(dialog, 'Remover');

    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'O membro mudou desde a leitura',
    );
    expect(api.workspace).toHaveBeenCalledTimes(2);
  });
});
