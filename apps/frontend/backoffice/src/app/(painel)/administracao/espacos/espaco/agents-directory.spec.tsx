import { fireEvent, render, screen, within } from '@testing-library/react';

import { succeeded } from '@/shared/api/api-result';

import {
  AdminProviders,
  accessFailure,
  DIRECTORY_DETAILS,
  fakeAccessApi,
} from '../../access-test-kit';
import { BUYING_SUMMARY } from './agents-test-kit';
import { WorkspaceScreen } from './workspace-screen';

vi.mock('next/navigation', () => ({
  useSearchParams: () => new URLSearchParams('id=w-1'),
  useRouter: () => ({ push: vi.fn() }),
}));

const MEMBERS_ONLY = {
  ...DIRECTORY_DETAILS,
  permissions: ['members:manage'],
};

async function open(
  tab: string,
  overrides: Parameters<typeof fakeAccessApi>[0],
) {
  const api = fakeAccessApi({
    workspace: vi.fn(async () => succeeded(MEMBERS_ONLY)),
    ...overrides,
  });
  render(
    <AdminProviders>
      <WorkspaceScreen api={api} />
    </AdminProviders>,
  );
  fireEvent.click(await screen.findByRole('tab', { name: tab }));
  return api;
}

describe('agentes no diretório', () => {
  it('aparecem em lista própria, com IA em texto', async () => {
    await open('Diretório', {
      agents: vi.fn(async () => succeeded([BUYING_SUMMARY])),
    });

    const region = screen.getByRole('region', { name: 'Agentes' });
    const item = await within(region).findByRole('listitem');
    expect(item.textContent).toContain('Triagem de Compras');
    expect(within(item).getByText('IA')).toBeTruthy();
  });

  it('sem agentes, diz que não há nenhum', async () => {
    await open('Diretório', {});

    expect(await screen.findByText('Nenhum agente.')).toBeTruthy();
  });

  it('na falha, oferece tentar de novo', async () => {
    const agents = vi
      .fn()
      .mockResolvedValueOnce(accessFailure(500, 'x'))
      .mockResolvedValue(succeeded([]));
    await open('Diretório', { agents });

    fireEvent.click(
      await screen.findByRole('button', { name: 'Tentar de novo' }),
    );

    expect(await screen.findByText('Nenhum agente.')).toBeTruthy();
  });
});

describe('remover quem supervisiona um agente', () => {
  it('diz quais agentes são e onde trocar a supervisora', async () => {
    const removeMember = vi.fn(async () =>
      accessFailure(
        409,
        'A pessoa supervisiona os agentes: Triagem de Compras. Defina outra supervisora antes de removê-la do espaço',
        'supervisor_in_use',
      ),
    );
    await open('Membros', { removeMember });
    fireEvent.click(screen.getAllByRole('button', { name: /^Remover/ })[0]);
    const dialog = await screen.findByRole('dialog');

    fireEvent.click(within(dialog).getByRole('button', { name: 'Remover' }));

    const alert = await within(dialog).findByRole('alert');
    expect(alert.textContent).toContain('Triagem de Compras');
    expect(alert.textContent).toContain('Isso se faz na aba Agentes.');
  });
});
