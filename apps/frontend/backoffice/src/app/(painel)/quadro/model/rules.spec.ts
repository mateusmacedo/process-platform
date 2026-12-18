import { configureBoard } from './board-settings';
import { testBoard } from './board-test-data';
import { BOARD_RULES, cleanRules, setRules } from './rules';

describe('cleanRules', () => {
  it('guarda só as regras ligadas', () => {
    expect(
      cleanRules({ parentWaitsChildren: true, doneWaitsProcess: false }),
    ).toEqual({ parentWaitsChildren: true });
    expect(cleanRules({})).toBeUndefined();
    expect(cleanRules(undefined)).toBeUndefined();
  });

  it('conhece as três barreiras do quadro', () => {
    const all = Object.fromEntries(BOARD_RULES.map((rule) => [rule, true]));
    expect(Object.keys(cleanRules(all) ?? {})).toHaveLength(3);
  });

  it('descarta um nome de reação antiga, que não é mais regra', () => {
    expect(
      cleanRules({ childInherits: true, doneWaitsBlockers: true }),
    ).toEqual({ doneWaitsBlockers: true });
  });
});

describe('setRules', () => {
  const config = testBoard({ rules: { doneWaitsProcess: true } }).config;

  it('troca o conjunto inteiro das regras', () => {
    expect(
      setRules({ config, rules: { doneWaitsBlockers: true } }).rules,
    ).toEqual({
      doneWaitsBlockers: true,
    });
    expect(setRules({ config, rules: {} }).rules).toBeUndefined();
  });

  it('devolve a própria configuração com as mesmas regras', () => {
    expect(
      setRules({
        config,
        rules: { doneWaitsProcess: true, parentWaitsChildren: false },
      }),
    ).toBe(config);
  });
});

describe('configureBoard com regras', () => {
  it('grava as regras na configuração do quadro', () => {
    const board = testBoard();
    const next = configureBoard({
      board,
      rules: { parentWaitsChildren: true },
    });
    expect(next.config.rules).toEqual({ parentWaitsChildren: true });
  });

  it('mantém o quadro quando as regras não mudam ou não vêm', () => {
    const board = testBoard({ rules: { parentWaitsChildren: true } });
    expect(
      configureBoard({ board, rules: { parentWaitsChildren: true } }),
    ).toBe(board);
    expect(configureBoard({ board })).toBe(board);
  });
});
