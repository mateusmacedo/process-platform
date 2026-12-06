import type { Board } from './model/board';
import { createBoard } from './model/board-state';
import { serviceBoardCommands } from './service-board-commands';
import { configureParts } from './service-board-configure';
import type { BoardIntent, IntentOutcome } from './store/board-intents';
import { SAVED } from './store/board-store';

const board: Board = createBoard({
  lanes: [
    {
      id: 'todo',
      title: 'A fazer',
      cards: [
        {
          id: 'a',
          title: 'A',
          labelIds: ['l-1'],
          checklist: [{ id: 'i-1', text: 'Fazer', done: false }],
        },
        { id: 'b', title: 'B' },
      ],
    },
    { id: 'doing', title: 'Em andamento', cards: [], hidden: true },
    { id: 'done', title: 'Concluído', cards: [] },
  ],
  config: {
    keyPrefix: 'QD',
    doneLaneId: 'done',
    rules: { childInherits: true },
  },
});

interface FakeStoreParams {
  /** Como cada intenção termina; sem ele, aceita com o id `novo`. */
  readonly outcome?: (intent: BoardIntent) => IntentOutcome;
  readonly current?: Board;
  /** O quadro da tela; sem ele, o quadro de três colunas. */
  readonly shown?: Board;
}

function setup(params: FakeStoreParams = {}) {
  const sent: BoardIntent[] = [];
  const refuse = vi.fn();
  const setArchiveLaneHidden = vi.fn();
  const store = {
    send: (intent: BoardIntent) => {
      sent.push(intent);
      const outcome = params.outcome?.(intent) ?? {
        kind: 'done' as const,
        createdId: 'novo',
      };
      return Promise.resolve(outcome);
    },
    snapshot: () => ({ board: params.current ?? board, status: SAVED }),
  };
  const commands = serviceBoardCommands({
    store,
    board: params.shown ?? board,
    refuse,
    setArchiveLaneHidden,
  });
  return { sent, refuse, setArchiveLaneHidden, commands };
}

const REFUSED: IntentOutcome = { kind: 'refused', message: 'Sem permissão.' };

describe('configureParts', () => {
  it('pede só o que mudou: prefixo válido, coluna de conclusão, regras e inícios automáticos', () => {
    const parts = configureParts({
      board,
      settings: {
        keyPrefix: 'vd',
        doneLaneId: null,
        rules: { parentWaitsChildren: true },
        startBindings: [],
      },
    });

    expect(parts.map((part) => part.intent)).toEqual([
      { kind: 'code-prefix', codePrefix: 'VD' },
      { kind: 'done-column', columnId: null },
      { kind: 'rule', rule: 'parentWaitsChildren', enabled: true },
      { kind: 'rule', rule: 'childInherits', enabled: false },
      { kind: 'legacy-bindings', startBindings: [], processes: [] },
    ]);
  });

  it('não pede nada quando nada mudou ou o prefixo é inválido', () => {
    const parts = configureParts({
      board,
      settings: {
        keyPrefix: '1',
        doneLaneId: 'done',
        rules: { childInherits: true },
        startBindings: board.config.startBindings,
      },
    });

    expect(parts).toEqual([]);
    expect(configureParts({ board, settings: {} })).toEqual([]);
  });
});

describe('serviceBoardCommands', () => {
  it('manda cada parte da configuração e avisa a que não foi salva', async () => {
    const { sent, refuse, commands } = setup({ outcome: () => REFUSED });

    commands.configure({ keyPrefix: 'VD' });
    await Promise.resolve();
    await Promise.resolve();

    expect(sent).toEqual([{ kind: 'code-prefix', codePrefix: 'VD' }]);
    expect(refuse).toHaveBeenCalledWith(
      'Não foi possível salvar o prefixo do código: Sem permissão.',
    );
  });

  it('cria coluna, card, etiqueta, tipo e cópias com o id do serviço, e não pede o que veio vazio', async () => {
    const { sent, commands } = setup();

    await expect(commands.addLane('  ')).resolves.toBeUndefined();
    await expect(commands.addLane(' Revisão ')).resolves.toBe('novo');
    await expect(
      commands.addCard({ laneId: 'todo', title: ' ' }),
    ).resolves.toBeUndefined();
    await expect(
      commands.addCard({ laneId: 'todo', title: 'C', parentId: 'a' }),
    ).resolves.toBe('novo');
    await expect(
      commands.createLabel({ name: '', color: 'info' }),
    ).resolves.toBeUndefined();
    await expect(
      commands.createLabel({ name: 'Urgente', color: 'danger', cardId: 'b' }),
    ).resolves.toBe('novo');
    await expect(
      commands.createCardType({ name: ' ', color: 'info' }),
    ).resolves.toBeUndefined();
    await expect(
      commands.createCardType({ name: 'Pedido', color: 'info' }),
    ).resolves.toBe('novo');
    await expect(commands.duplicateCard('a')).resolves.toBe('novo');
    await expect(commands.duplicateCardTree('a')).resolves.toBe('novo');
    await expect(
      commands.convertChecklistItem({ cardId: 'a', itemId: 'i-1' }),
    ).resolves.toBe('novo');

    expect(sent).toEqual([
      { kind: 'add-column', name: 'Revisão' },
      { kind: 'add-card', columnId: 'todo', title: 'C', parentId: 'a' },
      { kind: 'add-label', name: 'Urgente', color: 'danger' },
      { kind: 'card-label', cardId: 'b', labelId: 'novo', on: true },
      { kind: 'add-card-type', name: 'Pedido', color: 'info' },
      { kind: 'copy-card', cardId: 'a' },
      { kind: 'copy-card', cardId: 'a' },
      { kind: 'convert-checklist-item', cardId: 'a', itemId: 'i-1' },
    ]);
  });

  it('devolve `undefined` e avisa quando o serviço recusa a criação', async () => {
    const { refuse, commands } = setup({ outcome: () => REFUSED });

    await expect(commands.addLane('Revisão')).resolves.toBeUndefined();
    await expect(
      commands.createLabel({ name: 'Urgente', color: 'danger', cardId: 'b' }),
    ).resolves.toBeUndefined();

    expect(refuse).toHaveBeenCalledWith('Sem permissão.');
  });

  it('traduz a edição das colunas em intenções', () => {
    const { sent, commands } = setup();

    commands.renameLane({ laneId: 'todo', title: 'Fila' });
    commands.removeLane({ laneId: 'todo', moveCardsTo: 'done' });
    commands.removeLane({ laneId: 'doing' });
    commands.setWipLimit({ laneId: 'todo', limit: 3, strict: true });
    commands.setWipLimit({ laneId: 'todo', limit: undefined });
    commands.setLaneHidden({ laneId: 'todo', hidden: false });
    commands.showAllLanes();
    commands.setLaneLocked({ laneId: 'todo', locked: true });

    expect(sent).toEqual([
      { kind: 'rename-column', columnId: 'todo', name: 'Fila' },
      { kind: 'move-card', cardId: 'a', columnId: 'done' },
      { kind: 'move-card', cardId: 'b', columnId: 'done' },
      { kind: 'remove-column', columnId: 'todo' },
      { kind: 'remove-column', columnId: 'doing' },
      { kind: 'wip-limit', columnId: 'todo', limit: 3, strict: true },
      { kind: 'wip-limit', columnId: 'todo', limit: null, strict: false },
      { kind: 'show-column', columnId: 'todo', hidden: false },
      { kind: 'show-column', columnId: 'doing', hidden: false },
      { kind: 'lock-column', columnId: 'todo', locked: true },
    ]);
  });

  it('não esconde a última coluna que está na tela', () => {
    const shown = { ...board, lanes: board.lanes.slice(0, 2) };
    const { sent, commands } = setup({ shown });

    commands.setLaneHidden({ laneId: 'todo', hidden: true });

    expect(sent).toEqual([]);
  });

  it('esconde a coluna de arquivados só nesta tela', () => {
    const { sent, setArchiveLaneHidden, commands } = setup();

    commands.setArchiveLaneHidden(true);

    expect(setArchiveLaneHidden).toHaveBeenCalledWith(true);
    expect(sent).toEqual([]);
  });

  it('traduz o arraste do card no movimento, e o arraste sem mudança em nada', () => {
    const { sent, commands } = setup();
    const [todo, doing, done] = board.lanes;

    expect(commands.setLanes({ lanes: board.lanes })).toBe(true);
    const moved = commands.setLanes({
      lanes: [
        { ...todo, cards: todo?.cards.slice(1) ?? [] },
        doing,
        { ...done, cards: todo?.cards.slice(0, 1) ?? [] },
      ] as Board['lanes'],
    });

    expect(moved).toBe(true);
    expect(sent).toEqual([
      {
        kind: 'move-card',
        cardId: 'a',
        columnId: 'done',
        beforeCardId: undefined,
      },
    ]);
  });

  it('traduz as mudanças do conteúdo do card em intenções', () => {
    const { sent, commands } = setup();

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
      'archive-card',
      'restore-card',
      'blocker',
      'relation',
      'relation',
    ]);
    expect(sent[10]).toEqual({
      kind: 'check-item',
      cardId: 'a',
      itemId: 'i-1',
      done: true,
    });
    expect(sent[16]).toEqual({
      kind: 'card-label',
      cardId: 'a',
      labelId: 'l-1',
      on: false,
    });
    expect(sent[17]).toEqual({
      kind: 'card-label',
      cardId: 'b',
      labelId: 'l-1',
      on: true,
    });
  });

  it('devolve a recusa do bloqueador, sem avisar duas vezes', async () => {
    const { refuse, commands } = setup({ outcome: () => REFUSED });

    await expect(
      commands.addBlocker({ cardId: 'a', blockerId: 'b' }),
    ).resolves.toBe('Sem permissão.');
    expect(refuse).not.toHaveBeenCalled();

    const accepted = setup();
    await expect(
      accepted.commands.addBlocker({ cardId: 'a', blockerId: 'b' }),
    ).resolves.toBeUndefined();
  });
});
