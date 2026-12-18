import { describe, expect, it } from 'vitest';
import {
  toInbound,
  toInboundCreated,
  toInboundList,
  toReception,
  toReceptionPage,
} from './inbound-integration-contract-readers';

const CARD_BODY = {
  id: 'in-1',
  name: 'Pedidos do site',
  kind: 'CREATE_CARD',
  target: { boardId: 'board-1', columnId: 'col-1' },
  enabled: true,
  removalPending: false,
  clientId: 'client-in-1',
  scope: 'inbound/in-1',
  eventsPath: '/v1/inbound/in-1/events',
  revision: 2,
  createdAt: '2026-12-10T10:00:00Z',
  updatedAt: '2026-12-11T10:00:00Z',
};

const SIGNAL_BODY = {
  ...CARD_BODY,
  id: 'in-2',
  kind: 'SIGNAL_RUN',
  target: undefined,
};

describe('leitura da integração de entrada', () => {
  it('lê uma integração de cartão com o alvo', () => {
    expect(toInbound(CARD_BODY)).toMatchObject({
      id: 'in-1',
      kind: 'CREATE_CARD',
      target: { boardId: 'board-1', columnId: 'col-1' },
      revision: 2,
    });
  });

  it('lê uma integração de sinal sem alvo, como o serviço a omite', () => {
    expect(toInbound(SIGNAL_BODY)).toMatchObject({
      kind: 'SIGNAL_RUN',
      target: null,
    });
  });

  it('recusa uma integração de cartão sem alvo', () => {
    expect(toInbound({ ...CARD_BODY, target: undefined })).toBeNull();
  });

  it('recusa um alvo incompleto', () => {
    expect(
      toInbound({ ...CARD_BODY, target: { boardId: 'board-1' } }),
    ).toBeNull();
  });

  it('recusa um tipo desconhecido', () => {
    expect(toInbound({ ...CARD_BODY, kind: 'OUTRO' })).toBeNull();
  });

  it('recusa quando falta um campo do contrato', () => {
    expect(toInbound({ ...CARD_BODY, clientId: undefined })).toBeNull();
  });

  it('recusa quando não é um objeto', () => {
    expect(toInbound('texto')).toBeNull();
  });

  it('lê a lista e recusa a lista que não é um objeto', () => {
    expect(toInboundList({ items: [CARD_BODY, SIGNAL_BODY] })).toHaveLength(2);
    expect(toInboundList('nada')).toBeNull();
  });

  it('a criação traz o segredo e o endereço do token quando o serviço os manda', () => {
    expect(
      toInboundCreated({
        ...CARD_BODY,
        clientSecret: 'segredo',
        tokenUrl: 'https://auth/token',
      }),
    ).toEqual({
      integration: expect.objectContaining({ id: 'in-1' }),
      clientSecret: 'segredo',
      tokenUrl: 'https://auth/token',
    });
  });

  it('a repetição da criação vem sem segredo e sem endereço do token', () => {
    expect(toInboundCreated(CARD_BODY)).toMatchObject({
      clientSecret: null,
      tokenUrl: null,
    });
  });

  it('a criação recusa um corpo que não é uma integração', () => {
    expect(toInboundCreated({ id: 'x' })).toBeNull();
  });
});

describe('leitura das recepções', () => {
  const RECEPTION = {
    receivedAt: '2026-12-12T09:00:00Z',
    senderKey: 'erp',
    outcome: 'REJECTED',
    reason: null,
    kind: null,
    summary: null,
  };

  it('lê a recepção com os nulos explícitos do serviço', () => {
    expect(toReception(RECEPTION)).toEqual({
      receivedAt: '2026-12-12T09:00:00Z',
      senderKey: 'erp',
      outcome: 'REJECTED',
      reason: null,
      kind: null,
      summary: null,
    });
  });

  it('lê o tipo, o resumo e o motivo quando vêm preenchidos', () => {
    expect(
      toReception({
        ...RECEPTION,
        kind: 'CREATE_CARD',
        summary: 'Pedido 42 criado',
        reason: 'sem espera',
      }),
    ).toMatchObject({
      kind: 'CREATE_CARD',
      summary: 'Pedido 42 criado',
      reason: 'sem espera',
    });
  });

  it('recusa uma recepção sem remetente, que o contrato não deixa nulo', () => {
    expect(toReception({ ...RECEPTION, senderKey: null })).toBeNull();
  });

  it('recusa um resultado desconhecido', () => {
    expect(toReception({ ...RECEPTION, outcome: 'TALVEZ' })).toBeNull();
  });

  it('recusa uma recepção sem instante', () => {
    expect(toReception({ ...RECEPTION, receivedAt: undefined })).toBeNull();
  });

  it('recusa um valor que não é objeto', () => {
    expect(toReception(42)).toBeNull();
  });

  it('a página leva o cursor quando há mais e nulo na última', () => {
    expect(
      toReceptionPage({ items: [RECEPTION], nextCursor: '1' }),
    ).toMatchObject({ nextCursor: '1' });
    expect(
      toReceptionPage({ items: [RECEPTION], nextCursor: null }),
    ).toMatchObject({ nextCursor: null });
  });

  it('recusa a página que não é objeto ou tem recepção inválida', () => {
    expect(toReceptionPage('x')).toBeNull();
    expect(toReceptionPage({ items: [{ outcome: 'X' }] })).toBeNull();
  });
});
