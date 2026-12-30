import { fireEvent, render, screen, within } from '@testing-library/react';

import {
  browserWouldAsk,
  expectAsksOnceClicked,
  expectAsksOnceFilled,
} from '@/core/session/leaving-test-kit';
import type { PanelApi } from '@/shared/api/panel-api';

import {
  AdminProviders,
  DIRECTORY_DETAILS,
  fakeAccessApi,
  LEGAL_DETAILS,
  sessionWith,
} from './access-test-kit';
import {
  openCreation as openConnectionCreation,
  renderConnections,
} from './conexoes/connections-test-kit';
import { InvitePerson } from './espacos/espaco/invite-person';
import { WorkspaceScreen } from './espacos/espaco/workspace-screen';
import { WorkspacesScreen } from './espacos/workspaces-screen';
import { renderIntegrations } from './integracoes/integrations-test-kit';
import { openDialog, renderPartners } from './parceiros/partners-test-kit';
import { PersonCreateForm } from './pessoas/person-create-form';

vi.mock('next/navigation', () => ({
  usePathname: () => '/administracao',
  useSearchParams: () => new URLSearchParams('id=w-1'),
  useRouter: () => ({ push: vi.fn(), replace: vi.fn() }),
}));

function accessApi() {
  return fakeAccessApi({
    workspace: vi.fn(async () => ({
      ok: true as const,
      value: DIRECTORY_DETAILS,
    })),
  });
}

const BOARD_STUB = {
  listBoards: vi.fn(async () => ({
    ok: true as const,
    value: { items: [], nextCursor: null },
  })),
} as unknown as PanelApi['board'];

interface Opening {
  readonly button: string;
  readonly tab?: string;
}

async function openInWorkspace({ button, tab }: Opening): Promise<HTMLElement> {
  render(
    <AdminProviders>
      <WorkspaceScreen api={accessApi()} />
    </AdminProviders>,
  );
  if (tab) {
    fireEvent.click(await screen.findByRole('tab', { name: tab }));
  }
  fireEvent.click(await screen.findByRole('button', { name: button }));
  return screen.findByRole('dialog');
}

describe('formulários da administração avisam antes de se perder', () => {
  it('papéis de um membro que já participa', async () => {
    const dialog = await openInWorkspace({
      button: 'Trocar os papéis de bia@example.com',
    });

    expectAsksOnceClicked(within(dialog).getByLabelText('Gestor'));
  });

  it('pessoa escolhida para entrar no espaço', async () => {
    const searchPeople = vi.fn(async () => ({
      ok: true as const,
      value: {
        items: [
          {
            id: 'p-caio',
            name: 'Caio',
            email: 'caio@example.com',
            active: true,
          },
        ],
        nextCursor: null,
      },
    }));
    const api = { ...accessApi(), searchPeople };
    render(
      <AdminProviders>
        <WorkspaceScreen api={api} />
      </AdminProviders>,
    );
    const search = await screen.findByLabelText(
      'Buscar pessoa por nome ou e-mail',
    );
    fireEvent.change(search, { target: { value: 'caio' } });
    fireEvent.submit(search);
    const found = await screen.findByRole('list', {
      name: 'Pessoas encontradas',
    });

    expectAsksOnceClicked(within(found).getByRole('button', { name: /Caio/ }));
  });

  it('nova conexão', async () => {
    renderConnections();

    const dialog = await openConnectionCreation();

    expectAsksOnceFilled(within(dialog).getByLabelText('Nome'), 'ERP');
  });

  it('novo parceiro', async () => {
    renderPartners();

    const dialog = await openDialog('Novo parceiro');

    expectAsksOnceFilled(within(dialog).getByLabelText('Nome'), 'Aurora');
  });

  it('novo webhook', async () => {
    renderIntegrations({ board: BOARD_STUB });

    const dialog = await openDialog('Novo webhook');

    expectAsksOnceFilled(within(dialog).getByLabelText('Nome'), 'Pedidos');
  });

  it('nova integração de entrada', async () => {
    renderIntegrations({ board: BOARD_STUB });
    fireEvent.click(screen.getByRole('tab', { name: /entrada/i }));

    const dialog = await openDialog('Nova integração');

    expectAsksOnceFilled(within(dialog).getByLabelText('Nome'), 'ERP');
  });

  it('novo espaço de trabalho', async () => {
    render(
      <AdminProviders session={sessionWith({ platformAdmin: true })}>
        <WorkspacesScreen api={fakeAccessApi()} />
      </AdminProviders>,
    );

    const field = await screen.findByLabelText('Novo espaço de trabalho');

    expectAsksOnceFilled(field, 'Compras');
  });

  it('renomear o espaço', async () => {
    const dialog = await openInWorkspace({ button: 'Renomear espaço' });

    expectAsksOnceFilled(
      within(dialog).getByLabelText('Nome do espaço'),
      'Jurídico e contratos',
    );
  });

  it('convite de uma pessoa', () => {
    render(
      <AdminProviders>
        <InvitePerson
          api={fakeAccessApi()}
          onInvited={vi.fn()}
          workspace={LEGAL_DETAILS}
        />
      </AdminProviders>,
    );
    fireEvent.click(screen.getByRole('button', { name: 'Convidar pessoa' }));

    expectAsksOnceFilled(screen.getByLabelText('E-mail'), 'bia@example.com');
  });

  it('novo papel', async () => {
    const dialog = await openInWorkspace({
      button: 'Novo papel',
      tab: 'Papéis',
    });

    expectAsksOnceFilled(
      within(dialog).getByLabelText('Nome do papel'),
      'Revisor',
    );
  });

  it('novo grupo, cargo ou unidade', async () => {
    const dialog = await openInWorkspace({
      button: 'Novo grupo, cargo ou unidade',
      tab: 'Diretório',
    });

    expectAsksOnceFilled(within(dialog).getByLabelText('Nome'), 'Fiscal');
  });

  it('atributos de um membro', async () => {
    const dialog = await openInWorkspace({
      button: 'Editar os atributos de Ana',
    });
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Adicionar atributo' }),
    );
    const keys = within(dialog).getAllByLabelText(/^Chave do atributo/);

    fireEvent.change(keys[keys.length - 1], { target: { value: 'turno' } });

    expect(browserWouldAsk()).toBe(true);
  });

  it('nova pessoa', () => {
    render(
      <AdminProviders>
        <PersonCreateForm api={fakeAccessApi()} onCreated={vi.fn()} />
      </AdminProviders>,
    );

    expectAsksOnceFilled(screen.getByLabelText('E-mail'), 'bia@example.com');
  });
});
