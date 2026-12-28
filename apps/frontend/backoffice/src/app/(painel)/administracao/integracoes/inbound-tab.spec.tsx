import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { failed, succeeded } from '@/shared/api/api-result';
import type { BoardApi } from '@/shared/api/board-api';
import type { BoardSummary, ColumnData } from '@/shared/api/board-contract';
import { createFakeInboundApi } from '@/shared/api/inbound-integration-api-fake';
import type {
  InboundIntegrationData,
  InboundReception,
} from '@/shared/api/inbound-integration-contract';
import { INBOUND_INTEGRATION_LIMIT } from '@/shared/api/inbound-integration-errors';
import { renderIntegrations } from './integrations-test-kit';

const BOARD = {
  id: 'board-1',
  name: 'Vendas',
  codePrefix: 'VND',
  rules: [],
  doneColumnId: null,
  labels: [],
  cardCount: 0,
  revision: 1,
} as unknown as BoardSummary;

const COLUMN = {
  id: 'col-1',
  name: 'Entrada',
  wip: null,
  hidden: false,
  locked: false,
} as unknown as ColumnData;

/** Um quadro falso: a lista e o seletor leem só a lista de quadros e as colunas do quadro. */
function boardStub(): BoardApi {
  return {
    listBoards: vi.fn(async () =>
      succeeded({ items: [BOARD], nextCursor: null }),
    ),
    viewBoard: vi.fn(async () => succeeded({ ...BOARD, columns: [COLUMN] })),
  } as unknown as BoardApi;
}

function cardIntegration(
  overrides: Partial<InboundIntegrationData> = {},
): InboundIntegrationData {
  return {
    id: 'in-1',
    name: 'Pedidos',
    kind: 'CREATE_CARD',
    target: { boardId: 'board-1', columnId: 'col-1' },
    enabled: true,
    removalPending: false,
    clientId: 'client-in-1',
    scope: 'inbound/in-1',
    eventsPath: '/v1/inbound/in-1/events',
    revision: 1,
    createdAt: '2026-12-10T10:00:00Z',
    updatedAt: '2026-12-10T10:00:00Z',
    ...overrides,
  };
}

function openInbound() {
  fireEvent.click(screen.getByRole('tab', { name: 'Entradas' }));
}

const RECEPTION: InboundReception = {
  receivedAt: '2026-12-12T09:00:00Z',
  senderKey: 'erp',
  outcome: 'ACCEPTED',
  reason: null,
  kind: 'CREATE_CARD',
  summary: 'Pedido 42 criado',
};

describe('aba Entradas da tela de integrações', () => {
  it('lista as integrações com o destino pelo nome do quadro e da coluna', async () => {
    renderIntegrations({
      inbound: createFakeInboundApi([cardIntegration()]),
      board: boardStub(),
    });
    openInbound();
    expect(await screen.findByText('Pedidos')).toBeTruthy();
    expect(screen.getByText('Cria cartão')).toBeTruthy();
    expect(await screen.findByText('Vendas / Entrada')).toBeTruthy();
    expect(screen.getByText('Ligada')).toBeTruthy();
  });

  it('mostra o selo de revogação pendente e não deixa ligar ou desligar', async () => {
    renderIntegrations({
      inbound: createFakeInboundApi([
        cardIntegration({ removalPending: true }),
      ]),
      board: boardStub(),
    });
    openInbound();
    expect(await screen.findByText('Em revogação')).toBeTruthy();
    expect(
      screen.getByRole('button', { name: 'Desligar integração Pedidos' }),
    ).toHaveProperty('disabled', true);
  });

  it('cria um cartão com quadro e coluna e mostra a credencial uma vez', async () => {
    const inbound = createFakeInboundApi();
    renderIntegrations({ inbound, board: boardStub() });
    openInbound();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Nova integração' }),
    );
    fireEvent.change(screen.getByLabelText('Nome'), {
      target: { value: 'Pedidos do site' },
    });
    fireEvent.change(await screen.findByLabelText('Quadro'), {
      target: { value: 'board-1' },
    });
    fireEvent.change(await screen.findByLabelText('Coluna'), {
      target: { value: 'col-1' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Criar integração' }));

    const credential = await screen.findByRole('region', {
      name: 'Credencial de "Pedidos do site"',
    });
    expect(within(credential).getByText('client-inbound-1')).toBeTruthy();
    expect(
      within(credential).getByText(/inbound-secret-inbound-1/),
    ).toBeTruthy();
    expect(
      within(credential).getByText(/O segredo só aparece agora/),
    ).toBeTruthy();
    expect(within(credential).getByText(/Caminho relativo/)).toBeTruthy();

    fireEvent.click(
      within(credential).getByRole('button', { name: 'Entendi, fechar' }),
    );
    expect(screen.queryByText(/inbound-secret-inbound-1/)).toBeNull();
  });

  it('mostra o endereço de envio completo quando o ambiente informa a origem', async () => {
    renderIntegrations({
      board: boardStub(),
      integrationEventsOrigin: 'https://eventos.exemplo.com/',
    });
    openInbound();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Nova integração' }),
    );
    fireEvent.change(screen.getByLabelText('Nome'), {
      target: { value: 'Aprovação' },
    });
    fireEvent.change(screen.getByLabelText('Tipo'), {
      target: { value: 'SIGNAL_RUN' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Criar integração' }));

    const credential = await screen.findByRole('region', {
      name: 'Credencial de "Aprovação"',
    });

    expect(
      within(credential).getAllByText(/https:\/\/eventos\.exemplo\.com\/[^/]/)
        .length,
    ).toBeGreaterThan(0);
    expect(within(credential).queryByText(/Caminho relativo/)).toBeNull();
  });

  it('pede nome e alvo antes de mandar a criação de cartão', async () => {
    const inbound = createFakeInboundApi();
    const createSpy = vi.spyOn(inbound, 'createIntegration');
    renderIntegrations({ inbound, board: boardStub() });
    openInbound();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Nova integração' }),
    );
    fireEvent.click(screen.getByRole('button', { name: 'Criar integração' }));

    expect(
      await screen.findByText('Dê um nome para a integração.'),
    ).toBeTruthy();
    expect(
      screen.getByText('Escolha o quadro onde o cartão entra.'),
    ).toBeTruthy();
    expect(createSpy).not.toHaveBeenCalled();
  });

  it('cria um sinal de execução sem seletor de quadro', async () => {
    const inbound = createFakeInboundApi();
    renderIntegrations({ inbound, board: boardStub() });
    openInbound();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Nova integração' }),
    );
    fireEvent.change(screen.getByLabelText('Nome'), {
      target: { value: 'Aprovação' },
    });
    fireEvent.change(screen.getByLabelText('Tipo'), {
      target: { value: 'SIGNAL_RUN' },
    });
    expect(screen.queryByLabelText('Quadro')).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: 'Criar integração' }));

    await screen.findByRole('region', { name: 'Credencial de "Aprovação"' });
    expect(inbound.integrations()[0]).toMatchObject({
      kind: 'SIGNAL_RUN',
      target: null,
    });
  });

  it('liga e desliga pela linha, com a revisão atual', async () => {
    const inbound = createFakeInboundApi([cardIntegration()]);
    renderIntegrations({ inbound, board: boardStub() });
    openInbound();
    fireEvent.click(
      await screen.findByRole('button', {
        name: 'Desligar integração Pedidos',
      }),
    );
    await waitFor(() => expect(inbound.integrations()[0]?.enabled).toBe(false));
    expect(inbound.integrations()[0]?.revision).toBe(2);
  });

  it('revoga só depois da confirmação', async () => {
    const inbound = createFakeInboundApi([cardIntegration()]);
    renderIntegrations({ inbound, board: boardStub() });
    openInbound();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Revogar integração Pedidos' }),
    );
    expect(
      screen.getByText(/Os eventos já aceitos continuam aceitos/),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Revogar integração' }));
    await waitFor(() => expect(inbound.integrations()).toHaveLength(0));
    expect(
      await screen.findByText('Nenhuma integração de entrada neste espaço.'),
    ).toBeTruthy();
  });

  it('mostra as recepções e carrega a página seguinte', async () => {
    const inbound = createFakeInboundApi([cardIntegration()]);
    inbound.setReceptionPages('in-1', [
      [RECEPTION],
      [{ ...RECEPTION, outcome: 'REJECTED', reason: 'sem espera' }],
    ]);
    renderIntegrations({ inbound, board: boardStub() });
    openInbound();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Ver recepções de Pedidos' }),
    );
    expect(await screen.findByText('Aceita')).toBeTruthy();
    expect(screen.getByText('Pedido 42 criado')).toBeTruthy();
    expect(
      screen.getByRole('columnheader', { name: 'Chave do remetente' }),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Carregar mais' }));
    expect(await screen.findByText('Recusada')).toBeTruthy();
    expect(screen.getByText('sem espera')).toBeTruthy();
  });

  it('avisa que a recepção não existe quando a lista está vazia', async () => {
    const inbound = createFakeInboundApi([cardIntegration()]);
    renderIntegrations({ inbound, board: boardStub() });
    openInbound();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Ver recepções de Pedidos' }),
    );
    expect(await screen.findByText(/Nenhuma recepção ainda/)).toBeTruthy();
  });

  it('desabilita a criação no limite de integrações', async () => {
    const seed = Array.from({ length: INBOUND_INTEGRATION_LIMIT }, (_, index) =>
      cardIntegration({ id: `in-${index}`, name: `Integração ${index}` }),
    );
    renderIntegrations({
      inbound: createFakeInboundApi(seed),
      board: boardStub(),
    });
    openInbound();
    expect(
      await screen.findByRole('button', { name: 'Nova integração' }),
    ).toHaveProperty('disabled', true);
    expect(screen.getByText(/o limite/)).toBeTruthy();
  });

  it('mostra o erro da leitura da lista', async () => {
    const inbound = createFakeInboundApi([cardIntegration()]);
    inbound.failNext('listIntegrations', { status: 500 });
    renderIntegrations({ inbound, board: boardStub() });
    openInbound();
    expect(
      await screen.findByText(
        'O servidor encontrou um problema. Tente de novo em instantes.',
      ),
    ).toBeTruthy();
  });

  it('mostra o motivo quando a alteração é recusada pela revisão', async () => {
    const inbound = createFakeInboundApi([cardIntegration()]);
    inbound.failNext('changeIntegration', {
      status: 412,
      code: 'precondition_failed',
    });
    renderIntegrations({ inbound, board: boardStub() });
    openInbound();
    fireEvent.click(
      await screen.findByRole('button', {
        name: 'Desligar integração Pedidos',
      }),
    );
    expect(
      await screen.findByText(
        'Esta integração mudou em outro lugar depois que você a abriu. Recarregue a lista e tente de novo.',
      ),
    ).toBeTruthy();
    expect(inbound.integrations()[0]?.enabled).toBe(true);
  });

  it('mantém a revogação pendente na janela quando o serviço a recusa', async () => {
    const inbound = createFakeInboundApi([cardIntegration()]);
    inbound.failNext('revokeIntegration', {
      status: 409,
      code: 'inbound_integration_removal_pending',
    });
    renderIntegrations({ inbound, board: boardStub() });
    openInbound();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Revogar integração Pedidos' }),
    );
    fireEvent.click(screen.getByRole('button', { name: 'Revogar integração' }));
    expect(
      await screen.findByText(
        'A revogação desta integração não terminou. Ela só pode ser revogada de novo.',
      ),
    ).toBeTruthy();
    expect(inbound.integrations()).toHaveLength(1);
  });

  it('mostra o motivo quando a criação é recusada pelo serviço', async () => {
    const inbound = createFakeInboundApi();
    inbound.failNext('createIntegration', {
      status: 422,
      code: 'inbound_integration_invalid',
      fields: [{ name: 'name', message: 'nome já usado' }],
    });
    renderIntegrations({ inbound, board: boardStub() });
    openInbound();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Nova integração' }),
    );
    fireEvent.change(screen.getByLabelText('Nome'), {
      target: { value: 'Pedidos' },
    });
    fireEvent.change(await screen.findByLabelText('Quadro'), {
      target: { value: 'board-1' },
    });
    fireEvent.change(await screen.findByLabelText('Coluna'), {
      target: { value: 'col-1' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Criar integração' }));
    expect(
      await screen.findByText(
        'O serviço recusou um campo da integração. Confira o nome e o alvo. nome já usado',
      ),
    ).toBeTruthy();
    expect(inbound.integrations()).toHaveLength(0);
  });

  it('mostra os ids no lugar dos nomes quando os quadros não carregam', async () => {
    const failing = {
      listBoards: vi.fn(async () => failed({ kind: 'server', status: 500 })),
      viewBoard: vi.fn(async () => failed({ kind: 'server', status: 500 })),
    } as unknown as BoardApi;
    renderIntegrations({
      inbound: createFakeInboundApi([cardIntegration()]),
      board: failing,
    });
    openInbound();
    expect(await screen.findByText('board-1 / col-1')).toBeTruthy();
  });

  it('tenta de novo a leitura das colunas do quadro escolhido', async () => {
    const board = {
      listBoards: vi.fn(async () =>
        succeeded({ items: [BOARD], nextCursor: null }),
      ),
      viewBoard: vi
        .fn()
        .mockResolvedValueOnce(failed({ kind: 'server', status: 500 }))
        .mockResolvedValue(succeeded({ ...BOARD, columns: [COLUMN] })),
    } as unknown as BoardApi;
    renderIntegrations({ inbound: createFakeInboundApi(), board });
    openInbound();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Nova integração' }),
    );
    fireEvent.change(await screen.findByLabelText('Quadro'), {
      target: { value: 'board-1' },
    });
    fireEvent.click(
      await screen.findByRole('button', { name: 'Tentar de novo' }),
    );
    expect(await screen.findByLabelText('Coluna')).toBeTruthy();
  });

  it('mostra a falha quando a alteração não grava', async () => {
    const inbound = createFakeInboundApi([cardIntegration()]);
    inbound.failNext('changeIntegration', { status: 500 });
    renderIntegrations({ inbound, board: boardStub() });
    openInbound();
    fireEvent.click(
      await screen.findByRole('button', {
        name: 'Desligar integração Pedidos',
      }),
    );
    expect(
      await screen.findByText(
        'O servidor encontrou um problema. Tente de novo em instantes.',
      ),
    ).toBeTruthy();
  });

  it('avisa que o espaço não tem quadros quando a lista vem vazia', async () => {
    const board = {
      listBoards: vi.fn(async () => succeeded({ items: [], nextCursor: null })),
      viewBoard: vi.fn(),
    } as unknown as BoardApi;
    renderIntegrations({ inbound: createFakeInboundApi(), board });
    openInbound();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Nova integração' }),
    );
    expect(
      await screen.findByText('Este espaço ainda não tem quadros.'),
    ).toBeTruthy();
  });

  it('pede a coluna quando o quadro foi escolhido e a coluna ficou vazia', async () => {
    renderIntegrations({
      inbound: createFakeInboundApi(),
      board: boardStub(),
    });
    openInbound();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Nova integração' }),
    );
    fireEvent.change(screen.getByLabelText('Nome'), {
      target: { value: 'Pedidos' },
    });
    fireEvent.change(await screen.findByLabelText('Quadro'), {
      target: { value: 'board-1' },
    });
    await screen.findByLabelText('Coluna');
    fireEvent.click(screen.getByRole('button', { name: 'Criar integração' }));
    expect(
      await screen.findByText('Escolha a coluna onde o cartão entra.'),
    ).toBeTruthy();
  });

  it('mostra a falha quando os quadros não carregam no formulário', async () => {
    const board = {
      listBoards: vi.fn(async () => failed({ kind: 'server', status: 500 })),
      viewBoard: vi.fn(),
    } as unknown as BoardApi;
    renderIntegrations({ inbound: createFakeInboundApi(), board });
    openInbound();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Nova integração' }),
    );
    expect(
      await screen.findByText(
        'O servidor encontrou um problema. Tente de novo em instantes.',
      ),
    ).toBeTruthy();
  });

  it('envia pelo formulário com a ligada desmarcada', async () => {
    const inbound = createFakeInboundApi();
    renderIntegrations({ inbound, board: boardStub() });
    openInbound();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Nova integração' }),
    );
    fireEvent.change(screen.getByLabelText('Nome'), {
      target: { value: 'Pedidos' },
    });
    fireEvent.change(await screen.findByLabelText('Quadro'), {
      target: { value: 'board-1' },
    });
    fireEvent.change(await screen.findByLabelText('Coluna'), {
      target: { value: 'col-1' },
    });
    fireEvent.click(screen.getByLabelText('Ligada'));
    const form = screen.getByLabelText('Nome').closest('form');
    fireEvent.submit(form as HTMLFormElement);
    await screen.findByRole('region', { name: 'Credencial de "Pedidos"' });
    expect(inbound.integrations()[0]?.enabled).toBe(false);
  });

  it('descarta a leitura de colunas que termina depois de fechar a janela', async () => {
    let finishColumns: (value: unknown) => void = () => undefined;
    const board = {
      listBoards: vi.fn(async () =>
        succeeded({ items: [BOARD], nextCursor: null }),
      ),
      viewBoard: vi.fn(
        () =>
          new Promise((resolve) => {
            finishColumns = resolve;
          }),
      ),
    } as unknown as BoardApi;
    renderIntegrations({ inbound: createFakeInboundApi(), board });
    openInbound();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Nova integração' }),
    );
    fireEvent.change(await screen.findByLabelText('Quadro'), {
      target: { value: 'board-1' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }));
    expect(screen.queryByLabelText('Quadro')).toBeNull();
    finishColumns(succeeded({ ...BOARD, columns: [COLUMN] }));
    await waitFor(() => expect(board.viewBoard).toHaveBeenCalledTimes(1));
    expect(screen.queryByLabelText('Coluna')).toBeNull();
  });

  it('mostra só a mensagem geral quando a criação falha sem campos listados', async () => {
    const inbound = createFakeInboundApi();
    inbound.failNext('createIntegration', { status: 500 });
    renderIntegrations({ inbound, board: boardStub() });
    openInbound();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Nova integração' }),
    );
    fireEvent.change(screen.getByLabelText('Nome'), {
      target: { value: 'Pedidos' },
    });
    fireEvent.change(await screen.findByLabelText('Quadro'), {
      target: { value: 'board-1' },
    });
    fireEvent.change(await screen.findByLabelText('Coluna'), {
      target: { value: 'col-1' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Criar integração' }));
    expect(
      await screen.findByText(
        'O servidor encontrou um problema. Tente de novo em instantes.',
      ),
    ).toBeTruthy();
  });

  it('mostra traço no tipo e no resumo da recepção quando o serviço manda nulos', async () => {
    const inbound = createFakeInboundApi([cardIntegration()]);
    inbound.setReceptionPages('in-1', [
      [{ ...RECEPTION, kind: null, summary: null, reason: null }],
    ]);
    renderIntegrations({ inbound, board: boardStub() });
    openInbound();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Ver recepções de Pedidos' }),
    );
    expect(await screen.findByText('Aceita')).toBeTruthy();
    const dialog = screen.getByRole('dialog', {
      name: 'Recepções de "Pedidos"',
    });
    expect(within(dialog).getAllByText('—').length).toBeGreaterThanOrEqual(3);
  });

  it('revogar a integração da credencial aberta tira o segredo do DOM', async () => {
    const inbound = createFakeInboundApi();
    renderIntegrations({ inbound, board: boardStub() });
    openInbound();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Nova integração' }),
    );
    fireEvent.change(screen.getByLabelText('Nome'), {
      target: { value: 'Pedidos do site' },
    });
    fireEvent.change(await screen.findByLabelText('Quadro'), {
      target: { value: 'board-1' },
    });
    fireEvent.change(await screen.findByLabelText('Coluna'), {
      target: { value: 'col-1' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Criar integração' }));
    await screen.findByRole('region', {
      name: 'Credencial de "Pedidos do site"',
    });
    const secret = inbound.secrets().get('inbound-1') ?? '';
    expect(document.body.textContent).toContain(secret);

    fireEvent.click(
      await screen.findByRole('button', {
        name: 'Revogar integração Pedidos do site',
      }),
    );
    fireEvent.click(screen.getByRole('button', { name: 'Revogar integração' }));
    await waitFor(() => expect(inbound.integrations()).toHaveLength(0));
    await waitFor(() =>
      expect(
        screen.queryByRole('region', { name: /Credencial de/ }),
      ).toBeNull(),
    );
    expect(document.body.textContent).not.toContain(secret);
  });
});
