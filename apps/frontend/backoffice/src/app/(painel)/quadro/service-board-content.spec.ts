import {
  REFUSED,
  setupServiceCommands,
} from './service-board-commands-test-kit';

describe('serviceBoardCommands, conteúdo do card', () => {
  it('traduz o texto, a coluna, o pai, o responsável, o prazo e o checklist em intenções', () => {
    const { sent, commands } = setupServiceCommands();

    commands.updateCard({ cardId: 'a', patch: { title: 'A2' } });
    commands.moveCardToLane({ cardId: 'a', laneId: 'done' });
    commands.setParent({ cardId: 'b', parentId: 'a' });
    commands.setParent({ cardId: 'b', parentId: undefined });
    commands.setAssignee({ cardId: 'a', assigneeId: 'p-1' });
    commands.setAssignee({ cardId: 'a', assigneeId: undefined });
    commands.setDueDate({ cardId: 'a', dueDate: '2026-12-10' });
    commands.setDueDate({ cardId: 'a', dueDate: undefined });
    commands.setDueDone({ cardId: 'a', done: true });
    commands.addChecklistItem({ cardId: 'a', text: 'Revisar' });
    commands.toggleChecklistItem({ cardId: 'a', itemId: 'i-1' });
    commands.removeChecklistItem({ cardId: 'a', itemId: 'i-1' });

    expect(sent.map((intent) => intent.kind)).toEqual([
      'edit-card',
      'move-card',
      'parent',
      'parent',
      'assignee',
      'assignee',
      'due',
      'due',
      'due-done',
      'add-checklist-item',
      'check-item',
      'remove-checklist-item',
    ]);
    expect(sent[10]).toEqual({
      kind: 'check-item',
      cardId: 'a',
      itemId: 'i-1',
      done: true,
    });
  });

  it('traduz os comentários, os anexos, as etiquetas e os tipos em intenções', () => {
    const { sent, commands } = setupServiceCommands();

    commands.addComment({ cardId: 'a', text: 'Olá' });
    commands.removeComment({ cardId: 'a', commentId: 'k-1' });
    commands.addAttachment({
      cardId: 'a',
      attachment: { name: 'a.txt', url: 'data:text/plain;base64,QQ==' },
    });
    commands.removeAttachment({ cardId: 'a', attachmentId: 'f-1' });
    commands.toggleLabel({ cardId: 'a', labelId: 'l-1' });
    commands.toggleLabel({ cardId: 'b', labelId: 'l-1' });
    commands.updateLabel({ labelId: 'l-1', patch: { name: 'Novo' } });
    commands.removeLabel('l-1');
    commands.setCardType({ cardId: 'a', typeId: 't-1' });
    commands.setCardType({ cardId: 'a', typeId: undefined });
    commands.updateCardType({ typeId: 't-1', patch: { color: 'info' } });
    commands.removeCardType('t-1');

    expect(sent.map((intent) => intent.kind)).toEqual([
      'add-comment',
      'remove-comment',
      'add-attachment',
      'remove-attachment',
      'card-label',
      'card-label',
      'edit-label',
      'remove-label',
      'set-card-type',
      'set-card-type',
      'edit-card-type',
      'remove-card-type',
    ]);
    expect(sent[4]).toEqual({
      kind: 'card-label',
      cardId: 'a',
      labelId: 'l-1',
      on: false,
    });
    expect(sent[5]).toEqual({
      kind: 'card-label',
      cardId: 'b',
      labelId: 'l-1',
      on: true,
    });
  });

  it('traduz o arquivo, os bloqueios e as relações em intenções', () => {
    const { sent, commands } = setupServiceCommands();

    commands.archiveCard('a');
    commands.restoreArchived('a');
    commands.removeBlocker({ cardId: 'a', blockerId: 'b' });
    commands.addRelation({
      cardId: 'a',
      relation: {
        boardId: 'b-2',
        boardName: 'Outro',
        cardId: 'x',
        key: 'OU-1',
        title: 'X',
      },
    });
    commands.removeRelation({
      cardId: 'a',
      target: { boardId: 'b-2', cardId: 'x' },
    });

    expect(sent.map((intent) => intent.kind)).toEqual([
      'archive-card',
      'restore-card',
      'blocker',
      'relation',
      'relation',
    ]);
  });

  it('não manda ao serviço o título nem o nome em branco, só o que veio junto', () => {
    const { sent, commands } = setupServiceCommands();

    commands.updateCard({ cardId: 'a', patch: { title: '  ' } });
    commands.updateCard({
      cardId: 'a',
      patch: { title: '', description: 'Nota' },
    });
    commands.updateLabel({ labelId: 'l-1', patch: { name: ' ' } });
    commands.updateLabel({
      labelId: 'l-1',
      patch: { name: '', color: 'info' },
    });
    commands.updateCardType({ typeId: 't-1', patch: { name: '  ' } });
    commands.updateCardType({
      typeId: 't-1',
      patch: { name: ' Pedido ', color: 'success' },
    });

    expect(sent).toEqual([
      {
        kind: 'edit-card',
        cardId: 'a',
        title: undefined,
        description: 'Nota',
      },
      { kind: 'edit-label', labelId: 'l-1', name: undefined, color: 'info' },
      {
        kind: 'edit-card-type',
        typeId: 't-1',
        name: 'Pedido',
        color: 'success',
      },
    ]);
  });

  it('manda ao serviço o título e o nome sem os espaços das pontas', () => {
    const { sent, commands } = setupServiceCommands();

    commands.updateCard({ cardId: 'a', patch: { title: ' A2 ' } });
    commands.updateLabel({ labelId: 'l-1', patch: { name: ' Nova ' } });

    expect(sent).toEqual([
      { kind: 'edit-card', cardId: 'a', title: 'A2', description: undefined },
      { kind: 'edit-label', labelId: 'l-1', name: 'Nova', color: undefined },
    ]);
  });

  it('devolve a recusa do bloqueador, sem avisar duas vezes', async () => {
    const { refuse, commands } = setupServiceCommands({
      outcome: () => REFUSED,
    });

    await expect(
      commands.addBlocker({ cardId: 'a', blockerId: 'b' }),
    ).resolves.toBe('Sem permissão.');
    expect(refuse).not.toHaveBeenCalled();

    const accepted = setupServiceCommands();
    await expect(
      accepted.commands.addBlocker({ cardId: 'a', blockerId: 'b' }),
    ).resolves.toBeUndefined();
  });
});
