import { boardWithTodo } from './command-store-test-kit';
import { failureOf, ON_BOARD, setupFake } from './fake-service-test-kit';

describe('tipos de card do serviço simulado', () => {
  it('conta os cards do tipo, inclusive os arquivados, e recusa remover o tipo em uso', async () => {
    const { service, key, onCard } = setupFake(
      boardWithTodo([{ id: 'k-a', title: 'Papel', typeId: 't-task' }]),
    );
    await service.cards.archiveCard({ ...onCard('k-a'), ...key() });

    const view = await service.board.viewBoard(ON_BOARD);
    const removed = await service.board.removeCardType({
      ...ON_BOARD,
      ...key(),
      typeId: 't-task',
    });

    expect(
      view.ok && view.value.cardTypes.find((type) => type.id === 't-task'),
    ).toMatchObject({ cardCount: 1 });
    expect(failureOf(removed)).toMatchObject({
      status: 409,
      problem: { type: 'card_type_in_use' },
    });
  });

  it('recusa o 412 de quem muda ou remove o tipo com a revisão velha', async () => {
    const { service, key } = setupFake();

    const changed = await service.board.changeCardType({
      ...ON_BOARD,
      ...key(),
      typeId: 't-task',
      name: 'X',
      revision: 9,
    });
    const removed = await service.board.removeCardType({
      ...ON_BOARD,
      ...key(),
      typeId: 't-task',
      revision: 9,
    });

    expect(failureOf(changed)).toMatchObject({ status: 412 });
    expect(failureOf(removed)).toMatchObject({ status: 412 });
  });

  it('sobe a revisão do tipo a cada mudança e troca os campos sem pedir revisão', async () => {
    const { service, key } = setupFake();

    const changed = await service.board.changeCardType({
      ...ON_BOARD,
      ...key(),
      typeId: 't-task',
      name: 'Atividade',
      color: 'danger',
      revision: 1,
    });
    const defined = await service.board.defineCardTypeFields({
      ...ON_BOARD,
      ...key(),
      typeId: 't-task',
      fields: { type: 'object', properties: {} },
    });

    expect(changed).toMatchObject({
      ok: true,
      value: { name: 'Atividade', color: 'danger', revision: 2 },
    });
    expect(defined).toMatchObject({
      ok: true,
      value: { fields: { type: 'object', properties: {} }, revision: 3 },
    });
  });

  it('recusa com 400 o esquema fora do recorte, com cada ponto pelo caminho dele', async () => {
    const { service, key } = setupFake();
    const tooMany: Record<string, unknown> = {};
    for (let index = 0; index < 31; index += 1) {
      tooMany[`campo_${index}`] = { type: 'string', title: `Campo ${index}` };
    }

    const refused = await service.board.defineCardTypeFields({
      ...ON_BOARD,
      ...key(),
      typeId: 't-task',
      fields: {
        type: 'object',
        properties: {
          valor: { type: 'number', title: '' },
          estado: { type: 'string', title: 'Estado', enum: [] },
          nota: { type: 'string' },
          ok: { type: 'string', title: 'Ok', enum: 'sim' },
        },
      },
    });
    const crowded = await service.board.defineCardTypeFields({
      ...ON_BOARD,
      ...key(),
      typeId: 't-task',
      fields: { type: 'object', properties: tooMany },
    });

    expect(failureOf(refused)?.problem).toMatchObject({
      type: 'invalid_input',
      fields: [
        { name: 'properties.valor.title' },
        { name: 'properties.estado.enum' },
        { name: 'properties.nota.title' },
        { name: 'properties.ok.enum' },
      ],
    });
    expect(failureOf(crowded)?.problem).toMatchObject({
      fields: [{ name: 'properties' }],
    });
  });

  it('cria o tipo com os campos', async () => {
    const { service, key } = setupFake();

    const created = await service.board.addCardType({
      ...ON_BOARD,
      ...key(),
      name: 'Novo',
      color: 'info',
      fields: { type: 'object' },
    });

    expect(created).toMatchObject({
      ok: true,
      value: { name: 'Novo', fields: { type: 'object' }, revision: 1 },
    });
  });
});

describe('etiquetas e campo de transição do quadro do serviço simulado', () => {
  it('sobe a revisão do quadro a cada mudança do catálogo', async () => {
    const { service, key } = setupFake();

    const added = await service.board.addLabel({
      ...ON_BOARD,
      ...key(),
      name: 'Nova',
      color: 'success',
    });
    const changed = await service.board.changeLabel({
      ...ON_BOARD,
      ...key(),
      labelId: 'l-1',
      name: 'Crítico',
      revision: 2,
    });
    const removed = await service.board.removeLabel({
      ...ON_BOARD,
      ...key(),
      labelId: 'l-2',
      revision: 3,
    });

    expect(added).toMatchObject({ ok: true, value: { revision: 2 } });
    expect(changed).toMatchObject({
      ok: true,
      value: { id: 'l-1', name: 'Crítico', color: 'danger', revision: 3 },
    });
    expect(removed).toEqual({ ok: true, value: 4 });
  });

  it('recusa o 412 da etiqueta com a revisão velha do quadro e o 404 da que não existe', async () => {
    const { service, key } = setupFake();

    const stale = await service.board.changeLabel({
      ...ON_BOARD,
      ...key(),
      labelId: 'l-1',
      revision: 9,
    });
    const unknown = await service.board.removeLabel({
      ...ON_BOARD,
      ...key(),
      labelId: 'l-9',
    });

    expect(failureOf(stale)).toMatchObject({ status: 412 });
    expect(failureOf(unknown)).toMatchObject({ status: 404 });
  });

  it('guarda e tira o campo de transição do quadro', async () => {
    const { service, key } = setupFake();

    const stored = await service.board.storeLegacyBindings({
      ...ON_BOARD,
      ...key(),
      value: { startBindings: [] },
    });
    const removed = await service.board.storeLegacyBindings({
      ...ON_BOARD,
      ...key(),
      value: null,
    });

    expect(stored).toMatchObject({
      ok: true,
      value: { legacyBindings: { startBindings: [] } },
    });
    expect(removed).toMatchObject({
      ok: true,
      value: { legacyBindings: null },
    });
  });
});
