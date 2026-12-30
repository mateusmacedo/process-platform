import { act, fireEvent, render, screen } from '@testing-library/react';

import type { WorkspacesPage as WorkspacesPageBody } from '@/shared/api/access-contract';
import {
  API_ERROR_MESSAGES,
  type ApiResult,
  failed,
  succeeded,
} from '@/shared/api/api-result';

import {
  AdminProviders,
  accessFailure,
  fakeAccessApi,
  LEGAL,
  sessionWith,
} from '../access-test-kit';
import WorkspacesPage from './page';
import { WorkspacesScreen } from './workspaces-screen';

const SALES = { id: 'w-2', name: 'Vendas', permissions: [] };

function pageOf(
  items: WorkspacesPageBody['items'],
  nextCursor: string | null = null,
): ApiResult<WorkspacesPageBody> {
  return succeeded({ items, nextCursor });
}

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
    expect(screen.queryByRole('button', { name: 'Carregar mais' })).toBeNull();
  });

  it('carrega a página seguinte, acumula os espaços e some com o botão na última', async () => {
    const workspaces = vi
      .fn()
      .mockResolvedValueOnce(pageOf([LEGAL], 'c-2'))
      .mockResolvedValueOnce(pageOf([SALES]));
    const api = fakeAccessApi({ workspaces });
    render(
      <AdminProviders>
        <WorkspacesScreen api={api} />
      </AdminProviders>,
    );

    fireEvent.click(
      await screen.findByRole('button', { name: 'Carregar mais' }),
    );

    expect(await screen.findByRole('link', { name: 'Vendas' })).toBeTruthy();
    expect(screen.getByRole('link', { name: 'Jurídico' })).toBeTruthy();
    expect(workspaces).toHaveBeenLastCalledWith({ cursor: 'c-2' });
    expect(screen.queryByRole('button', { name: 'Carregar mais' })).toBeNull();
    expect(
      screen
        .getByRole('list', { name: 'Espaços de trabalho' })
        .getAttribute('aria-busy'),
    ).toBe('false');
  });

  it('mostra o erro ao carregar mais sem perder a lista e deixa tentar de novo', async () => {
    const workspaces = vi
      .fn()
      .mockResolvedValueOnce(pageOf([LEGAL], 'c-2'))
      .mockResolvedValueOnce(failed({ kind: 'network' }))
      .mockResolvedValueOnce(pageOf([SALES]));
    render(
      <AdminProviders>
        <WorkspacesScreen api={fakeAccessApi({ workspaces })} />
      </AdminProviders>,
    );

    fireEvent.click(
      await screen.findByRole('button', { name: 'Carregar mais' }),
    );

    expect((await screen.findByRole('alert')).textContent).toBe(
      API_ERROR_MESSAGES.network,
    );
    expect(screen.getByRole('link', { name: 'Jurídico' })).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Carregar mais' }));

    expect(await screen.findByRole('link', { name: 'Vendas' })).toBeTruthy();
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('conta uma permissão no singular', async () => {
    const api = fakeAccessApi({
      workspaces: vi.fn(async () =>
        pageOf([{ ...LEGAL, permissions: ['boards:read'] }]),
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
    const api = fakeAccessApi({ workspaces: vi.fn(async () => pageOf([])) });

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
      .mockResolvedValueOnce(pageOf([LEGAL]));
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

  it('cria o espaço, avisa e recarrega a lista da primeira página', async () => {
    const workspaces = vi
      .fn()
      .mockResolvedValueOnce(pageOf([LEGAL]))
      .mockResolvedValueOnce(pageOf([LEGAL, SALES]));
    const api = fakeAccessApi({ workspaces });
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
    expect(api.createWorkspace).toHaveBeenCalledWith({
      name: 'Vendas',
      idempotencyKey: expect.any(String),
    });
    expect(await screen.findByRole('link', { name: 'Vendas' })).toBeTruthy();
    expect(workspaces).toHaveBeenCalledTimes(2);
    expect(workspaces).toHaveBeenLastCalledWith();
    expect(
      (screen.getByLabelText('Novo espaço de trabalho') as HTMLInputElement)
        .value,
    ).toBe('');
  });

  it('relê a sessão depois de criar, para o seletor de espaço mostrar o novo', async () => {
    const recheck = vi.fn();
    const workspaces = vi
      .fn()
      .mockResolvedValueOnce(pageOf([LEGAL]))
      .mockResolvedValueOnce(pageOf([LEGAL, SALES]));
    render(
      <AdminProviders session={sessionWith({ platformAdmin: true, recheck })}>
        <WorkspacesScreen api={fakeAccessApi({ workspaces })} />
      </AdminProviders>,
    );
    await screen.findByRole('link', { name: 'Jurídico' });
    expect(recheck).not.toHaveBeenCalled();

    fireEvent.change(screen.getByLabelText('Novo espaço de trabalho'), {
      target: { value: 'Vendas' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Criar' }));

    expect(await screen.findByRole('link', { name: 'Vendas' })).toBeTruthy();
    expect(recheck).toHaveBeenCalledTimes(1);
  });

  it('ao recarregar, descarta a página seguinte que ainda estava a caminho', async () => {
    let answerMore: (page: ApiResult<WorkspacesPageBody>) => void = () => {};
    const workspaces = vi
      .fn()
      .mockResolvedValueOnce(pageOf([LEGAL], 'c-2'))
      .mockImplementationOnce(
        () =>
          new Promise((resolve) => {
            answerMore = resolve;
          }),
      )
      .mockResolvedValueOnce(pageOf([LEGAL, { ...SALES, name: 'Novo' }]));
    render(
      <AdminProviders session={sessionWith({ platformAdmin: true })}>
        <WorkspacesScreen api={fakeAccessApi({ workspaces })} />
      </AdminProviders>,
    );
    fireEvent.click(
      await screen.findByRole('button', { name: 'Carregar mais' }),
    );
    fireEvent.change(screen.getByLabelText('Novo espaço de trabalho'), {
      target: { value: 'Novo' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Criar' }));
    expect(await screen.findByRole('link', { name: 'Novo' })).toBeTruthy();

    await act(async () => {
      answerMore(pageOf([SALES]));
    });

    expect(screen.queryByRole('link', { name: 'Vendas' })).toBeNull();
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

  it('não envia o formulário com o nome em branco', async () => {
    const api = fakeAccessApi();
    render(
      <AdminProviders session={sessionWith({ platformAdmin: true })}>
        <WorkspacesScreen api={api} />
      </AdminProviders>,
    );
    await screen.findByRole('link', { name: 'Jurídico' });

    fireEvent.submit(screen.getByLabelText('Novo espaço de trabalho'));

    expect(api.createWorkspace).not.toHaveBeenCalled();
  });
});

describe('WorkspacesPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('tem o título da página', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => new Response('{"items":[]}', { status: 200 })),
    );

    render(
      <AdminProviders>
        <WorkspacesPage />
      </AdminProviders>,
    );

    expect(
      screen.getByRole('heading', { name: 'Espaços de trabalho' }),
    ).toBeTruthy();
    expect(
      await screen.findByText('Nenhum espaço de trabalho ainda.'),
    ).toBeTruthy();
  });
});
