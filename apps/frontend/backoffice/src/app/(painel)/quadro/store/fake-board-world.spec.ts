import { failureOf, ON_BOARD, setupFake } from './fake-service-test-kit';

describe('mundo do serviço simulado', () => {
  it('repete a resposta da mesma chave sem repetir o efeito', async () => {
    const { service, key } = setupFake();
    const idempotency = key();

    const first = await service.board.addColumn({
      ...ON_BOARD,
      ...idempotency,
      name: 'Revisão',
    });
    const second = await service.board.addColumn({
      ...ON_BOARD,
      ...idempotency,
      name: 'Revisão',
    });

    const view = await service.board.viewBoard(ON_BOARD);
    expect(second).toEqual(first);
    expect(view.ok && view.value.columns).toHaveLength(4);
    expect(service.calls.map((call) => call.method)).toEqual([
      'addColumn',
      'addColumn',
      'viewBoard',
    ]);
  });

  it('recusa a chave que já foi usada por outra rota', async () => {
    const { service, key } = setupFake();
    const idempotency = key();
    await service.board.addColumn({ ...ON_BOARD, ...idempotency, name: 'A' });

    const reused = await service.board.chooseRule({
      ...ON_BOARD,
      ...idempotency,
      rule: 'parentWaitsChildren',
      enabled: true,
    });

    expect(failureOf(reused)).toMatchObject({
      status: 409,
      problem: { type: 'idempotency_key_reused' },
    });
  });

  it('não gasta a chave na falha pedida pelo teste', async () => {
    const { service, key } = setupFake();
    const idempotency = key();
    service.failNext({ method: 'addColumn', failure: { kind: 'network' } });

    const failed = await service.board.addColumn({
      ...ON_BOARD,
      ...idempotency,
      name: 'A',
    });
    const retried = await service.board.addColumn({
      ...ON_BOARD,
      ...idempotency,
      name: 'A',
    });

    expect(failed).toMatchObject({ ok: false, error: { kind: 'network' } });
    expect(retried.ok).toBe(true);
  });

  it('falha com o code, o status e a classe de erro que o teste pede', async () => {
    const { service } = setupFake();
    service.failNext({
      method: 'viewBoard',
      failure: {
        kind: 'server',
        status: 503,
        code: 'board_unavailable',
      },
    });

    const failed = await service.board.viewBoard(ON_BOARD);

    expect(failureOf(failed)).toMatchObject({
      kind: 'server',
      status: 503,
      problem: { type: 'board_unavailable' },
    });
  });

  it('responde com o status 500 quando a falha pedida tem code e não tem status', async () => {
    const { service } = setupFake();
    service.failNext({
      method: 'viewBoard',
      failure: {
        kind: 'server',
        code: 'board_unavailable',
      },
    });

    const failed = await service.board.viewBoard(ON_BOARD);

    expect(failureOf(failed)).toMatchObject({
      kind: 'server',
      status: 500,
      problem: { type: 'board_unavailable' },
    });
  });
});
