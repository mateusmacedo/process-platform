import { fireEvent, render, screen, within } from '@testing-library/react';

import { failed, succeeded } from '@/shared/api/api-result';

import {
  AdminProviders,
  DIRECTORY_DETAILS,
  fakeAccessApi,
  LEGAL_DETAILS,
  TAX_GROUP,
} from '../../access-test-kit';
import { WorkspaceScreen } from './workspace-screen';

vi.mock('next/navigation', () => ({
  useRouter: () => ({ push: vi.fn() }),
  useSearchParams: () => new URLSearchParams('id=w-1'),
}));

const STALE = failed({
  kind: 'conflict',
  status: 412,
  problem: {
    type: 'precondition_failed',
    title: 'Revisão antiga',
    status: 412,
  },
});

const RENAMED_ELSEWHERE = {
  ...LEGAL_DETAILS,
  permissions: ['workspace:manage'],
  name: 'Contencioso',
  revision: 6,
};

describe('espaço: gravação sobre uma revisão que já mudou', () => {
  it('mostra o valor atual, conserva o digitado e manda a revisão relida', async () => {
    const workspace = vi
      .fn()
      .mockResolvedValueOnce(
        succeeded({ ...LEGAL_DETAILS, permissions: ['workspace:manage'] }),
      )
      .mockResolvedValue(succeeded(RENAMED_ELSEWHERE));
    const renameWorkspace = vi.fn(async () => STALE);
    const api = fakeAccessApi({ workspace, renameWorkspace });
    render(
      <AdminProviders>
        <WorkspaceScreen api={api} />
      </AdminProviders>,
    );
    fireEvent.click(
      await screen.findByRole('button', { name: 'Renomear espaço' }),
    );
    const dialog = await screen.findByRole('dialog');
    const name =
      within(dialog).getByLabelText<HTMLInputElement>('Nome do espaço');
    const save = () =>
      fireEvent.click(
        within(dialog).getByRole('button', { name: 'Salvar nome' }),
      );
    fireEvent.change(name, { target: { value: 'Tributário' } });

    save();
    const alert = await within(dialog).findByRole('alert');

    expect(alert.textContent).toContain('alterado por outra pessoa');
    await vi.waitFor(() =>
      expect(within(dialog).getByRole('alert').textContent).toContain(
        'Contencioso',
      ),
    );
    expect(name.value).toBe('Tributário');

    save();
    await vi.waitFor(() => expect(renameWorkspace).toHaveBeenCalledTimes(2));
    expect(renameWorkspace).toHaveBeenLastCalledWith(
      expect.objectContaining({ revision: 6, name: 'Tributário' }),
    );
  });
});

interface Edit {
  readonly api: ReturnType<typeof fakeAccessApi>;
  readonly tab: string;
  readonly open: string;
}

async function openEdit({ api, tab, open }: Edit): Promise<HTMLElement> {
  render(
    <AdminProviders>
      <WorkspaceScreen api={api} />
    </AdminProviders>,
  );
  fireEvent.click(await screen.findByRole('tab', { name: tab }));
  fireEvent.click(screen.getByRole('button', { name: open }));
  return screen.findByRole('dialog');
}

function readingTwice(changed: typeof DIRECTORY_DETAILS) {
  return vi
    .fn()
    .mockResolvedValueOnce(succeeded(DIRECTORY_DETAILS))
    .mockResolvedValue(succeeded(changed));
}

async function saveTwice(dialog: HTMLElement, button: string, now: string) {
  const save = () =>
    fireEvent.click(within(dialog).getByRole('button', { name: button }));
  save();
  await vi.waitFor(() =>
    expect(within(dialog).getByRole('alert').textContent).toContain(now),
  );
  save();
}

describe('papel, grupo e membro: outra pessoa gravou antes', () => {
  it('no papel, mostra o nome atual e reenvia com a revisão relida', async () => {
    const roles = DIRECTORY_DETAILS.roles.map((role) =>
      role.id === 'r-reader'
        ? { ...role, name: 'Consulta', revision: 20 }
        : role,
    );
    const updateRole = vi.fn(async () => STALE);
    const workspace = readingTwice({ ...DIRECTORY_DETAILS, roles });
    const dialog = await openEdit({
      api: fakeAccessApi({ workspace, updateRole }),
      tab: 'Papéis',
      open: 'Editar o papel Leitor',
    });
    await within(dialog).findByLabelText('Gerenciar papéis');

    await saveTwice(dialog, 'Salvar papel', 'Consulta');

    await vi.waitFor(() => expect(updateRole).toHaveBeenCalledTimes(2));
    expect(updateRole).toHaveBeenLastCalledWith(
      expect.objectContaining({ revision: 20 }),
    );
  });

  it('no grupo, mostra o nome atual e reenvia com a revisão relida', async () => {
    const groups = [{ ...TAX_GROUP, name: 'Tributos', revision: 30 }];
    const updateGroup = vi.fn(async () => STALE);
    const workspace = readingTwice({ ...DIRECTORY_DETAILS, groups });
    const dialog = await openEdit({
      api: fakeAccessApi({ workspace, updateGroup }),
      tab: 'Diretório',
      open: 'Editar o grupo Fiscal',
    });

    await saveTwice(dialog, 'Salvar alterações', 'Tributos');

    await vi.waitFor(() => expect(updateGroup).toHaveBeenCalledTimes(2));
    expect(updateGroup).toHaveBeenLastCalledWith(
      expect.objectContaining({ revision: 30 }),
    );
  });

  it('no membro, mostra o atributo atual e reenvia com a revisão relida', async () => {
    const members = DIRECTORY_DETAILS.members.map((member) =>
      member.personId === 'p-ana'
        ? { ...member, attributes: { regiao: 'Norte' }, revision: 40 }
        : member,
    );
    const changeMemberAttributes = vi.fn(async () => STALE);
    const workspace = readingTwice({ ...DIRECTORY_DETAILS, members });
    const dialog = await openEdit({
      api: fakeAccessApi({ workspace, changeMemberAttributes }),
      tab: 'Membros',
      open: 'Editar os atributos de Ana',
    });

    await saveTwice(dialog, 'Salvar atributos', 'Norte');

    await vi.waitFor(() =>
      expect(changeMemberAttributes).toHaveBeenCalledTimes(2),
    );
    expect(changeMemberAttributes).toHaveBeenLastCalledWith(
      expect.objectContaining({ revision: 40 }),
    );
  });
});
