import type { Board } from './model/board';
import {
  boardProcess,
  delegatedPair,
  processBoard,
  runningCard,
} from './model/process-test-data';
import {
  REFUSED,
  SERVICE_TEST_BOARD,
  setupServiceCommands,
} from './service-board-commands-test-kit';

const board: Board = SERVICE_TEST_BOARD;

describe('serviceBoardCommands', () => {
  it('cria coluna, card, etiqueta, tipo e cópias com o id do serviço, e não pede o que veio vazio', async () => {
    const { sent, commands } = setupServiceCommands();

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
    const { refuse, commands } = setupServiceCommands({
      outcome: () => REFUSED,
    });

    await expect(commands.addLane('Revisão')).resolves.toBeUndefined();
    await expect(
      commands.createLabel({ name: 'Urgente', color: 'danger', cardId: 'b' }),
    ).resolves.toBeUndefined();

    expect(refuse).toHaveBeenCalledWith('Sem permissão.');
  });

  it('traduz a edição das colunas em intenções', () => {
    const { sent, commands } = setupServiceCommands();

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

  it('renomeia a coluna sem os espaços das pontas e não pede nada com o nome vazio', () => {
    const { sent, commands } = setupServiceCommands();

    commands.renameLane({ laneId: 'todo', title: '   ' });
    commands.renameLane({ laneId: 'todo', title: '  Fila  ' });

    expect(sent).toEqual([
      { kind: 'rename-column', columnId: 'todo', name: 'Fila' },
    ]);
  });

  it('não esconde a última coluna que está na tela', () => {
    const shown = { ...board, lanes: board.lanes.slice(0, 2) };
    const { sent, commands } = setupServiceCommands({ shown });

    commands.setLaneHidden({ laneId: 'todo', hidden: true });

    expect(sent).toEqual([]);
  });

  it('esconde a coluna de arquivados só nesta tela', () => {
    const { sent, setArchiveLaneHidden, commands } = setupServiceCommands();

    commands.setArchiveLaneHidden(true);

    expect(setArchiveLaneHidden).toHaveBeenCalledWith(true);
    expect(sent).toEqual([]);
  });

  it('traduz o arraste do card no movimento, e o arraste sem mudança em nada', () => {
    const { sent, commands } = setupServiceCommands();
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

  it('recusa levar pela coluna do painel o card com processo em andamento para a conclusão', () => {
    const running = processBoard({
      todo: [runningCard({ id: 'c1' })],
      rules: { doneWaitsProcess: true },
      processes: [boardProcess()],
    });
    const { sent, refuse, commands } = setupServiceCommands({ shown: running });

    commands.moveCardToLane({ cardId: 'c1', laneId: 'done' });

    expect(sent).toEqual([]);
    expect(refuse).toHaveBeenCalledWith(
      expect.stringContaining('conclua ou cancele o processo'),
    );
  });

  it('leva pela coluna do painel o card filho para a conclusão e resolve a etapa do card dono, como no arraste', async () => {
    const { owner, child } = delegatedPair({
      ownerId: 'o',
      childId: 'c',
      stepRef: 'a',
    });
    const shown = processBoard({
      todo: [owner, child],
      processes: [boardProcess()],
    });
    const { sent, commands } = setupServiceCommands({ shown, current: shown });

    commands.moveCardToLane({ cardId: 'c', laneId: 'done' });
    await Promise.resolve();
    await Promise.resolve();

    expect(sent[0]).toEqual({
      kind: 'move-card',
      cardId: 'c',
      columnId: 'done',
    });
    expect(sent[1]).toMatchObject({ kind: 'card-process', cardId: 'o' });
  });
});
