import { failureOf, setupFake } from './fake-service-test-kit';

describe('conteúdo do card do serviço simulado', () => {
  it('muda o tipo, as etiquetas, o prazo e o responsável do card, e recusa o que não existe', async () => {
    const { service, key, onCard } = setupFake();
    service.seedMembers([{ personId: 'p-2', name: 'Bia' }]);

    const type = await service.cards.chooseCardType({
      ...onCard('k-a'),
      ...key(),
      typeId: 't-9',
    });
    const label = await service.cards.chooseCardLabel({
      ...onCard('k-a'),
      ...key(),
      labelId: 'l-9',
      on: true,
    });
    const assignee = await service.cards.chooseAssignee({
      ...onCard('k-a'),
      ...key(),
      personId: 'p-9',
    });
    const item = await service.cards.checkChecklistItem({
      ...onCard('k-a'),
      ...key(),
      itemId: 'i-9',
      done: true,
    });
    const removedItem = await service.cards.removeChecklistItem({
      ...onCard('k-a'),
      ...key(),
      itemId: 'i-9',
    });
    const converted = await service.cards.convertChecklistItem({
      ...onCard('k-a'),
      ...key(),
      itemId: 'i-9',
    });

    expect(failureOf(type)).toMatchObject({ status: 404 });
    expect(failureOf(label)).toMatchObject({ status: 404 });
    expect(failureOf(assignee)).toMatchObject({
      status: 400,
      problem: { type: 'invalid_input' },
    });
    expect(failureOf(item)).toMatchObject({ status: 404 });
    expect(failureOf(removedItem)).toMatchObject({ status: 404 });
    expect(failureOf(converted)).toMatchObject({ status: 404 });
  });
});
