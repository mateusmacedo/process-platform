import type { Board } from './model/board';
import { createBoard } from './model/board-state';
import { defaultFieldsOf, serviceCardCommands } from './service-card-commands';
import { createCommandKit } from './service-command-kit';
import type { BoardIntent, IntentOutcome } from './store/board-intents';
import { SAVED } from './store/board-store';

const board: Board = createBoard({
  lanes: [{ id: 'todo', title: 'A fazer', cards: [{ id: 'a', title: 'A' }] }],
  config: {
    keyPrefix: 'QD',
    cardTypes: [
      {
        id: 't-1',
        name: 'Pedido',
        color: 'info',
        fields: [
          {
            name: 'nota',
            title: 'Nota',
            type: 'string',
            defaultValue: 'NF-0',
            required: true,
          },
          { name: 'valor', title: 'Valor', type: 'number', required: false },
        ],
      },
    ],
  },
});

function setup(outcome: IntentOutcome = { kind: 'done' }) {
  const sent: BoardIntent[] = [];
  const refuse = vi.fn();
  const store = {
    send: (intent: BoardIntent) => {
      sent.push(intent);
      return Promise.resolve(outcome);
    },
    snapshot: () => ({ board, status: SAVED }),
  };
  const kit = createCommandKit({ board, sender: { store, refuse } });
  return { commands: serviceCardCommands(kit), sent, refuse };
}

describe('serviceCardCommands', () => {
  it('troca o tipo gravando os valores iniciais dos campos dele', () => {
    const { commands, sent } = setup();

    commands.setCardType({ cardId: 'a', typeId: 't-1' });
    commands.setCardType({ cardId: 'a', typeId: undefined });

    expect(sent).toEqual([
      {
        kind: 'set-card-type',
        cardId: 'a',
        typeId: 't-1',
        fields: { nota: 'NF-0' },
      },
      { kind: 'set-card-type', cardId: 'a', typeId: null, fields: undefined },
    ]);
  });

  it('grava os campos e não devolve recusa quando o serviço aceita', async () => {
    const { commands, sent } = setup();

    const refused = await commands.setCardFields({
      cardId: 'a',
      fields: { valor: 3 },
    });

    expect(refused).toEqual([]);
    expect(sent).toEqual([
      { kind: 'edit-card', cardId: 'a', fields: { valor: 3 } },
    ]);
  });

  it('devolve os campos recusados sem o aviso do quadro', async () => {
    const fields = [{ name: 'nota', message: 'campo obrigatório' }];
    const { commands, refuse } = setup({
      kind: 'refused',
      message: 'Confira os campos do tipo do cartão.',
      fields,
    });

    const refused = await commands.setCardFields({
      cardId: 'a',
      fields: { nota: null },
    });

    expect(refused).toBe(fields);
    expect(refuse).not.toHaveBeenCalled();
  });

  it('manda a recusa sem campos para o aviso do quadro', async () => {
    const { commands, refuse } = setup({ kind: 'refused', message: 'Não.' });

    const refused = await commands.setCardFields({
      cardId: 'a',
      fields: { nota: 'NF-2' },
    });

    expect(refused).toEqual([]);
    expect(refuse).toHaveBeenCalledWith('Não.');
  });
});

describe('defaultFieldsOf', () => {
  it('não tem valores sem tipo nem campo com valor inicial', () => {
    expect(defaultFieldsOf(undefined)).toBeUndefined();
    expect(
      defaultFieldsOf({ id: 't-2', name: 'Simples', color: 'info' }),
    ).toBeUndefined();
  });
});
