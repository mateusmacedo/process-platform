import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { failed, succeeded } from '@/shared/api/api-result';
import {
  connectionRefusal,
  fakeConnection,
  fakeConnectionApi,
} from '@/shared/api/connection-api-fake';

import { renderConnections } from './connections-test-kit';

const HTTP_WITH_SECRET = fakeConnection({
  connectionId: 'c-1',
  name: 'API de pedidos',
  idempotencyHeader: 'Idempotency-Key',
  authHeader: 'Authorization',
  secretConfigured: true,
});
const HTTP_WITHOUT_SECRET = fakeConnection({
  connectionId: 'c-2',
  name: 'Webhook de estoque',
  destination: 'https://estoque.exemplo.com',
  capacity: 10,
});
const EMAIL = fakeConnection({
  connectionId: 'c-3',
  name: 'Avisos',
  type: 'email',
  destination: 'avisos@exemplo.com',
});

describe('ConnectionsScreen', () => {
  it('lista as conexões do espaço com nome, tipo, destino, capacidade e se há segredo', async () => {
    const connections = fakeConnectionApi([
      HTTP_WITH_SECRET,
      HTTP_WITHOUT_SECRET,
      EMAIL,
    ]);
    renderConnections({ connections });

    const table = await screen.findByRole('table', {
      name: 'Conexões do espaço',
    });
    const rows = within(table).getAllByRole('row');
    expect(rows).toHaveLength(4);
    const [, first, second, third] = rows;
    expect(within(first).getByText('API de pedidos')).toBeTruthy();
    expect(within(first).getByText('HTTP')).toBeTruthy();
    expect(within(first).getByText('https://api.exemplo.com')).toBeTruthy();
    expect(within(first).getByText('Configurado')).toBeTruthy();
    expect(within(second).getByText('10')).toBeTruthy();
    expect(within(second).getByText('Não configurado')).toBeTruthy();
    expect(within(third).getByText('E-mail')).toBeTruthy();
    expect(within(third).getByText('avisos@exemplo.com')).toBeTruthy();
    expect(within(third).getByText('Não se aplica')).toBeTruthy();
  });

  it('mostra as chamadas por minuto e os domínios que a conexão de e-mail aceita', async () => {
    const connections = fakeConnectionApi([
      fakeConnection({ connectionId: 'c-1', ratePerMinute: 120 }),
      fakeConnection({
        connectionId: 'c-3',
        name: 'Avisos',
        type: 'email',
        destination: 'avisos@exemplo.com',
        allowedRecipientDomains: ['exemplo.com', 'parceiro.com.br'],
      }),
      fakeConnection({
        connectionId: 'c-4',
        name: 'Todos',
        type: 'email',
        destination: 'todos@exemplo.com',
      }),
    ]);
    renderConnections({ connections });

    const table = await screen.findByRole('table', {
      name: 'Conexões do espaço',
    });

    const headers = within(table).getAllByRole('columnheader');
    expect(headers.slice(3, 6).map((header) => header.textContent)).toEqual([
      'Capacidade',
      'Chamadas por minuto',
      'Domínios',
    ]);
    const [, http, restricted, open] = within(table).getAllByRole('row');
    expect(within(http).getByText('120')).toBeTruthy();
    expect(within(http).getByText('Não se aplica')).toBeTruthy();
    expect(
      within(restricted).getByText('exemplo.com, parceiro.com.br'),
    ).toBeTruthy();
    expect(within(open).getByText('Qualquer destinatário')).toBeTruthy();
  });

  it('pede só as conexões do workspace ativo', async () => {
    const connections = fakeConnectionApi([HTTP_WITH_SECRET]);
    const list = vi.spyOn(connections, 'listConnections');
    renderConnections({ connections });

    await screen.findByRole('table');

    expect(list).toHaveBeenCalledWith({
      workspaceId: 'w-1',
      cursor: undefined,
    });
  });

  it('mostra o carregamento enquanto a lista não chega', () => {
    const connections = fakeConnectionApi();
    vi.spyOn(connections, 'listConnections').mockReturnValue(
      new Promise(() => undefined),
    );
    renderConnections({ connections });

    expect(screen.getByText('Carregando as conexões…')).toBeTruthy();
  });

  it('sem conexões, diz que o espaço não tem nenhuma e oferece criar a primeira', async () => {
    renderConnections({ connections: fakeConnectionApi() });

    expect(
      await screen.findByText('Nenhuma conexão neste espaço.'),
    ).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Nova conexão' })).toBeTruthy();
  });

  it('mostra a falha da leitura e lê de novo com "Tentar de novo"', async () => {
    const connections = fakeConnectionApi([HTTP_WITH_SECRET]);
    connections.failNext(
      'listConnections',
      failed({ kind: 'server', status: 500 }),
    );
    renderConnections({ connections });

    const alert = await screen.findByRole('alert');
    expect(alert.textContent).toContain('O servidor encontrou um problema.');
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    expect(await screen.findByText('API de pedidos')).toBeTruthy();
  });

  it('sem workspace ativo, pede para escolher um e não lê nada', () => {
    const connections = fakeConnectionApi([HTTP_WITH_SECRET]);
    const list = vi.spyOn(connections, 'listConnections');
    renderConnections({ connections, workspaceId: null });

    expect(
      screen.getByText('Escolha um espaço de trabalho para ver as conexões.'),
    ).toBeTruthy();
    expect(list).not.toHaveBeenCalled();
  });

  it('lê a página seguinte com "Carregar mais" e mostra a falha dela sem tirar o que já veio', async () => {
    const connections = fakeConnectionApi();
    const list = vi.spyOn(connections, 'listConnections');
    list.mockResolvedValueOnce(
      succeeded({ items: [HTTP_WITH_SECRET], nextCursor: 'n-2' }),
    );
    list.mockResolvedValueOnce(
      connectionRefusal({ status: 503, code: 'process_unavailable' }),
    );
    list.mockResolvedValueOnce(
      succeeded({ items: [HTTP_WITHOUT_SECRET], nextCursor: null }),
    );
    renderConnections({ connections });

    fireEvent.click(
      await screen.findByRole('button', { name: 'Carregar mais' }),
    );
    const alert = await screen.findByRole('alert');
    expect(alert.textContent).toContain('não respondeu a tempo');
    expect(screen.getByText('API de pedidos')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Carregar mais' }));

    expect(await screen.findByText('Webhook de estoque')).toBeTruthy();
    expect(screen.getByText('API de pedidos')).toBeTruthy();
    expect(list).toHaveBeenLastCalledWith({
      workspaceId: 'w-1',
      cursor: 'n-2',
    });
    expect(screen.queryByRole('button', { name: 'Carregar mais' })).toBeNull();
  });
});

describe('ConnectionsScreen: remover', () => {
  async function openRemoval(name: string) {
    fireEvent.click(
      await screen.findByRole('button', { name: `Remover a conexão ${name}` }),
    );
    return screen.findByRole('dialog');
  }

  it('remove a conexão com a revisão lida e tira a linha da lista', async () => {
    const { connections } = renderConnections({
      connections: fakeConnectionApi([HTTP_WITH_SECRET]),
    });

    const dialog = await openRemoval('API de pedidos');
    expect(within(dialog).getByText(/serão apagados/)).toBeTruthy();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Remover' }));

    expect(
      await screen.findByText('Conexão "API de pedidos" removida.'),
    ).toBeTruthy();
    expect(
      await screen.findByText('Nenhuma conexão neste espaço.'),
    ).toBeTruthy();
    expect(connections.removals).toEqual([
      {
        workspaceId: 'w-1',
        connectionId: 'c-1',
        revision: 1,
        idempotencyKey: expect.any(String),
      },
    ]);
  });

  it('repete a chave quando a pessoa tenta remover de novo', async () => {
    const connections = fakeConnectionApi([HTTP_WITH_SECRET]);
    connections.markInUse('c-1');
    renderConnections({ connections });

    const dialog = await openRemoval('API de pedidos');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Remover' }));
    await within(dialog).findByRole('alert');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Remover' }));
    await waitFor(() => expect(connections.removals).toHaveLength(2));

    const [first, retry] = connections.removals;
    expect(retry?.idempotencyKey).toBe(first?.idempotencyKey);
  });

  it('recusada por estar em uso, explica o motivo, mantém a janela aberta e a conexão na lista', async () => {
    const connections = fakeConnectionApi([HTTP_WITH_SECRET]);
    connections.markInUse('c-1');
    renderConnections({ connections });

    const dialog = await openRemoval('API de pedidos');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Remover' }));

    const alert = await within(dialog).findByRole('alert');
    expect(alert.textContent).toBe(
      'Esta conexão é usada por uma versão publicada de um processo e não pode ser removida.',
    );
    expect(screen.getByRole('dialog')).toBeTruthy();
    expect(connections.connections()).toHaveLength(1);
    expect(screen.queryByText('Conexão "API de pedidos" removida.')).toBeNull();
  });

  it('cancelar não remove nada', async () => {
    const { connections } = renderConnections({
      connections: fakeConnectionApi([HTTP_WITH_SECRET]),
    });

    const dialog = await openRemoval('API de pedidos');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Cancelar' }));

    await waitFor(() => expect(connections.removals).toHaveLength(0));
    expect(connections.connections()).toHaveLength(1);
  });
});
