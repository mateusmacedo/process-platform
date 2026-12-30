import { describe, expect, it, vi } from 'vitest';

import { main, markInProgress, statusDivergences } from './issue-progress.mjs';

// 02:30 UTC de 31/12 ainda é 30/12 em Brasília.
const NOW = new Date('2026-12-31T02:30:00Z');
const STARTED = { status: 'In Progress', startDate: '2026-12-01' };

function fakeGitHub(issues) {
  return {
    readIssueProgress: vi.fn((number) => {
      const issue = issues[number];
      if (!issue) throw new Error(`#${number} não existe`);
      return {
        id: `N_${number}`,
        number,
        state: 'OPEN',
        status: 'In progress',
        parent: null,
        item: { id: `I_${number}`, status: 'Todo', startDate: null },
        ...issue,
      };
    }),
    readOpenIssuesProgress: vi.fn(() => Object.values(issues)),
    setIssueStatus: vi.fn(),
    setProjectFields: vi.fn(),
  };
}

function openIssue(number, status, item) {
  return { number, status, item };
}

function itemOf(number, fields) {
  return { item: { id: `I_${number}`, ...fields } };
}

describe('markInProgress', () => {
  it('põe em andamento a issue e a mãe, com a data de Brasília', () => {
    const github = fakeGitHub({ 326: { parent: 313 }, 313: {} });

    const result = markInProgress({ numbers: [326], github, now: NOW });

    expect(result).toEqual({ changed: [326, 313], problems: [] });
    expect(github.setProjectFields.mock.calls).toEqual([
      ['I_326', { Status: 'In Progress', 'Start date': '2026-12-30' }],
      ['I_313', { Status: 'In Progress', 'Start date': '2026-12-30' }],
    ]);
  });

  it('não muda nada na segunda vez', () => {
    const github = fakeGitHub({ 326: itemOf(326, STARTED) });

    const result = markInProgress({ numbers: [326], github, now: NOW });

    expect(result).toEqual({ changed: [], problems: [] });
    expect(github.setProjectFields).not.toHaveBeenCalled();
  });

  it('acerta o Status da própria issue quando só o Project está em dia', () => {
    const github = fakeGitHub({
      326: { status: 'Todo', ...itemOf(326, STARTED) },
    });

    const result = markInProgress({ numbers: [326], github, now: NOW });

    expect(result).toEqual({ changed: [326], problems: [] });
    expect(github.setIssueStatus).toHaveBeenCalledWith('N_326', 'In progress');
    expect(github.setProjectFields).not.toHaveBeenCalled();
  });

  it('acerta o Status da issue mesmo fora do Project', () => {
    const github = fakeGitHub({ 326: { status: 'Todo', item: null } });

    const result = markInProgress({ numbers: [326], github, now: NOW });

    expect(result).toEqual({
      changed: [326],
      problems: ['#326 está fora do Project 6'],
    });
    expect(github.setIssueStatus).toHaveBeenCalledWith('N_326', 'In progress');
  });

  it('guarda a data que já existe', () => {
    const github = fakeGitHub({
      326: itemOf(326, { status: 'Todo', startDate: '2026-12-01' }),
    });

    markInProgress({ numbers: [326], github, now: NOW });

    expect(github.setProjectFields).toHaveBeenCalledWith('I_326', {
      Status: 'In Progress',
    });
  });

  it('não mexe em issue fechada nem na mãe dela', () => {
    const github = fakeGitHub({ 326: { state: 'CLOSED', parent: 313 } });

    const result = markInProgress({ numbers: [326], github, now: NOW });

    expect(result).toEqual({ changed: [], problems: [] });
    expect(github.readIssueProgress).toHaveBeenCalledTimes(1);
  });

  it('lê uma vez só a mãe de duas issues', () => {
    const github = fakeGitHub({
      325: { parent: 313 },
      326: { parent: 313 },
      313: {},
    });

    markInProgress({ numbers: [325, 326], github, now: NOW });

    expect(github.readIssueProgress).toHaveBeenCalledTimes(3);
  });

  it('relata a issue fora do Project e a que falha, e segue nas outras', () => {
    const github = fakeGitHub({ 325: { item: null }, 326: {} });

    const result = markInProgress({ numbers: [1, 325, 326], github, now: NOW });

    expect(result.changed).toEqual([326]);
    expect(result.problems).toEqual([
      '#1: #1 não existe',
      '#325 está fora do Project 6',
    ]);
  });
});

describe('statusDivergences', () => {
  it('aponta os Status diferentes e a data que falta', () => {
    const github = fakeGitHub({
      1: openIssue(1, 'Todo', STARTED),
      2: openIssue(2, 'In progress', { status: 'Todo', startDate: null }),
      3: openIssue(3, 'In progress', {
        status: 'In Progress',
        startDate: null,
      }),
      4: openIssue(4, null, { status: null, startDate: null }),
    });

    expect(statusDivergences(github)).toEqual([
      '#1: Status Todo na issue e In Progress no Project',
      '#2: Status In progress na issue e Todo no Project',
      '#3: em andamento, sem o Start date',
      '#4: Status vazio na issue e vazio no Project',
    ]);
  });

  it('aceita as que batem e ignora a que está fora do Project', () => {
    const github = fakeGitHub({
      1: openIssue(1, 'In progress', STARTED),
      2: openIssue(2, 'Todo', { status: 'Todo', startDate: null }),
      3: openIssue(3, 'Todo', null),
    });

    expect(statusDivergences(github)).toEqual([]);
  });
});

describe('issue-progress', () => {
  function run(argv, issues = {}) {
    const output = { log: [], error: [] };
    const code = main(
      argv,
      {
        github: fakeGitHub(issues),
        log: (text) => output.log.push(text),
        error: (text) => output.error.push(text),
      },
      NOW,
    );
    return { code, output };
  }

  it('diz o que mudou', () => {
    const { code, output } = run(['--issue', '326'], { 326: {} });

    expect(code).toBe(0);
    expect(output.log).toEqual(['issues postas em andamento: #326']);
  });

  it('com --check, devolve 0 quando os dois Status batem', () => {
    const { code, output } = run(['--check'], {
      1: openIssue(1, 'In progress', STARTED),
    });

    expect(code).toBe(0);
    expect(output.log).toEqual([
      'issues abertas: o Status da issue e o do Project batem',
    ]);
  });

  it('com --check, devolve 1 e diz qual issue diverge', () => {
    const { code, output } = run(['--check'], {
      1: openIssue(1, 'Todo', STARTED),
    });

    expect(code).toBe(1);
    expect(output.error).toEqual([
      'issue-progress: #1: Status Todo na issue e In Progress no Project',
    ]);
  });

  it('diz quando não há o que mudar', () => {
    const { code, output } = run(['--issue', '326'], {
      326: itemOf(326, STARTED),
    });

    expect(code).toBe(0);
    expect(output.log).toEqual(['issues em andamento: nada a mudar']);
  });

  it('devolve 1 quando alguma não pôde ser marcada', () => {
    const { code, output } = run(['--issue', '9']);

    expect(code).toBe(1);
    expect(output.error).toEqual(['issue-progress: #9: #9 não existe']);
  });

  it.each([[[]], [['--issue', 'abc']], [['--outra']]])(
    'mostra o uso com os argumentos %j',
    (argv) => {
      const { code, output } = run(argv);

      expect(code).toBe(2);
      expect(output.error[0]).toContain('Uso: node tools/ai/github/issue-prog');
    },
  );

  it('mostra a ajuda', () => {
    const { code, output } = run(['--help']);

    expect(code).toBe(0);
    expect(output.log[0]).toContain('Uso:');
  });
});
