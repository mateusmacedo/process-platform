import { fireEvent, render, screen } from '@testing-library/react';

import { failed, succeeded } from '@/shared/api/api-result';

import {
  AdminProviders,
  accessFailure,
  fakeAccessApi,
  LEGAL,
  sessionWith,
} from '../access-test-kit';
import WorkspacesPage from './page';
import { WorkspacesScreen } from './workspaces-screen';

describe('WorkspacesScreen', () => {
  it('lista os espaços com o link para cada um e as permissões da pessoa', async () => {
    render(
      <AdminProviders>
        <WorkspacesScreen api={fakeAccessApi()} />
      </AdminProviders>,
    );

    expect(screen.getByText('Carregando os espaços de trabalho…')).toBeTruthy();
    const link = await screen.findByRole('link', { name: 'Jurídico' });
    expect(link.getAttribute('href')).toBe(
      '/administracao/espacos/espaco?id=w-1',
    );
    expect(screen.getByText('2 permissões suas')).toBeTruthy();
  });

  it('conta uma permissão no singular', async () => {
    const api = fakeAccessApi({
      workspaces: vi.fn(async () =>
        succeeded([{ ...LEGAL, permissions: ['boards:read'] }]),
      ),
    });

    render(
      <AdminProviders>
        <WorkspacesScreen api={api} />
      </AdminProviders>,
    );

    expect(await screen.findByText('1 permissão sua')).toBeTruthy();
  });

  it('sem espaços, diz que não há nenhum', async () => {
    const api = fakeAccessApi({ workspaces: vi.fn(async () => succeeded([])) });

    render(
      <AdminProviders>
        <WorkspacesScreen api={api} />
      </AdminProviders>,
    );

    expect(
      await screen.findByText('Nenhum espaço de trabalho ainda.'),
    ).toBeTruthy();
  });

  it('mostra o erro e tenta de novo', async () => {
    const workspaces = vi
      .fn()
      .mockResolvedValueOnce(failed({ kind: 'network' }))
      .mockResolvedValueOnce(succeeded([LEGAL]));
    const api = fakeAccessApi({ workspaces });

    render(
      <AdminProviders>
        <WorkspacesScreen api={api} />
      </AdminProviders>,
    );

    fireEvent.click(
      await screen.findByRole('button', { name: 'Tentar de novo' }),
    );

    expect(await screen.findByRole('link', { name: 'Jurídico' })).toBeTruthy();
    expect(workspaces).toHaveBeenCalledTimes(2);
  });

  it('só quem administra a plataforma vê o formulário de criar', async () => {
    render(
      <AdminProviders>
        <WorkspacesScreen api={fakeAccessApi()} />
      </AdminProviders>,
    );

    await screen.findByRole('link', { name: 'Jurídico' });
    expect(screen.queryByLabelText('Novo espaço de trabalho')).toBeNull();
  });

  it('cria o espaço, avisa e recarrega a lista', async () => {
    const api = fakeAccessApi();
    render(
      <AdminProviders session={sessionWith({ platformAdmin: true })}>
        <WorkspacesScreen api={api} />
      </AdminProviders>,
    );
    const create = screen.getByRole('button', { name: 'Criar' });
    expect(create.hasAttribute('disabled')).toBe(true);

    fireEvent.change(screen.getByLabelText('Novo espaço de trabalho'), {
      target: { value: '  Vendas  ' },
    });
    fireEvent.click(create);

    expect(await screen.findByText('Espaço "Vendas" criado.')).toBeTruthy();
    expect(api.createWorkspace).toHaveBeenCalledWith('Vendas');
    expect(api.workspaces).toHaveBeenCalledTimes(2);
    expect(
      (screen.getByLabelText('Novo espaço de trabalho') as HTMLInputElement)
        .value,
    ).toBe('');
  });

  it('mostra a recusa do access ao criar', async () => {
    const api = fakeAccessApi({
      createWorkspace: vi.fn(async () =>
        accessFailure(409, 'Já existe um espaço com esse nome'),
      ),
    });
    render(
      <AdminProviders session={sessionWith({ platformAdmin: true })}>
        <WorkspacesScreen api={api} />
      </AdminProviders>,
    );

    fireEvent.change(screen.getByLabelText('Novo espaço de trabalho'), {
      target: { value: 'Jurídico' },
    });
    fireEvent.submit(screen.getByLabelText('Novo espaço de trabalho'));

    expect((await screen.findByRole('alert')).textContent).toBe(
      'Já existe um espaço com esse nome',
    );
  });

  it('não envia o formulário com o nome em branco', () => {
    const api = fakeAccessApi();
    render(
      <AdminProviders session={sessionWith({ platformAdmin: true })}>
        <WorkspacesScreen api={api} />
      </AdminProviders>,
    );

    fireEvent.submit(screen.getByLabelText('Novo espaço de trabalho'));

    expect(api.createWorkspace).not.toHaveBeenCalled();
  });
});

describe('WorkspacesPage', () => {
  it('tem o título da página', () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => new Response('[]', { status: 200 })),
    );

    render(
      <AdminProviders>
        <WorkspacesPage />
      </AdminProviders>,
    );

    expect(
      screen.getByRole('heading', { name: 'Espaços de trabalho' }),
    ).toBeTruthy();
    vi.unstubAllGlobals();
  });
});
