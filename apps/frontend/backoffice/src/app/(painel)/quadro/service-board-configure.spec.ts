import {
  REFUSED,
  SERVICE_TEST_BOARD,
  setupServiceCommands,
} from './service-board-commands-test-kit';
import { configureParts } from './service-board-configure';

const board = SERVICE_TEST_BOARD;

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

describe('serviceBoardCommands, configuração', () => {
  it('manda cada parte da configuração e avisa a que não foi salva', async () => {
    const { sent, refuse, commands } = setupServiceCommands({
      outcome: () => REFUSED,
    });

    commands.configure({ keyPrefix: 'VD' });
    await Promise.resolve();
    await Promise.resolve();

    expect(sent).toEqual([{ kind: 'code-prefix', codePrefix: 'VD' }]);
    expect(refuse).toHaveBeenCalledWith(
      'Não foi possível salvar o prefixo do código: Sem permissão.',
    );
  });
});
