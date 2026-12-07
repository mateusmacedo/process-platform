import { describe, expect, it } from 'vitest';

import { createGitHub, runCommand } from './gh.mjs';

const FIELDS = {
  fields: [
    {
      id: 'F-status',
      name: 'Status',
      options: [
        { id: 'O-todo', name: 'Todo' },
        { id: 'O-progress', name: 'In Progress' },
      ],
    },
    { id: 'F-estimate', name: 'Estimate' },
  ],
};

function fakeRun(responses) {
  const calls = [];
  const run = (bin, args, options) => {
    calls.push({ bin, args, options });
    const key = args.slice(0, 2).join(' ');
    const response = responses[key] ?? { stdout: '' };
    return { status: 0, stderr: '', ...response };
  };
  return { run, calls };
}

describe('runCommand', () => {
  it('devolve a saída e o código do processo', () => {
    const result = runCommand(
      process.execPath,
      [
        '-e',
        'process.stdout.write(require("fs").readFileSync(0, "utf8")); process.exit(3)',
      ],
      { input: 'eco' },
    );
    expect(result).toEqual({ status: 3, stdout: 'eco', stderr: '' });
  });

  it('lança quando o binário não existe', () => {
    expect(() => runCommand('binario-que-nao-existe-gh', [])).toThrow(
      'binario-que-nao-existe-gh',
    );
  });
});

describe('createGitHub', () => {
  it('lança com a mensagem do gh quando o comando falha', () => {
    const github = createGitHub(() => ({
      status: 1,
      stdout: '',
      stderr: 'HTTP 404\n',
    }));
    expect(() => github.gh(['issue', 'view', '9'])).toThrow(
      'gh issue view falhou: HTTP 404',
    );
  });

  it('manda a consulta GraphQL pelo stdin e devolve o data', () => {
    const { run, calls } = fakeRun({
      'api graphql': {
        stdout: '{"data":{"repository":{"issue":{"id":"I_1"}}}}',
      },
    });
    expect(createGitHub(run).issueNodeId(21)).toBe('I_1');
    const sent = JSON.parse(calls[0].options.input);
    expect(sent.variables).toEqual({
      owner: 'mateusmacedo',
      name: 'process-platform',
      number: 21,
    });
  });

  it('lança os erros do GraphQL e a issue inexistente', () => {
    const failing = createGitHub(
      fakeRun({
        'api graphql': { stdout: '{"errors":[{"message":"sem acesso"}]}' },
      }).run,
    );
    expect(() => failing.addBlockedBy('I_1', 'I_2')).toThrow('sem acesso');
    const missing = createGitHub(
      fakeRun({
        'api graphql': { stdout: '{"data":{"repository":{"issue":null}}}' },
      }).run,
    );
    expect(() => missing.issueNodeId(999)).toThrow('#999 não existe');
  });

  it('cria a issue e lê os IDs da criação pelo GraphQL', () => {
    const { run, calls } = fakeRun({
      'api graphql': {
        stdout:
          '{"data":{"createIssue":{"issue":{"number":30}},"viewer":{"id":"U"}}}',
      },
    });
    const github = createGitHub(run);
    expect(github.createIssue({ title: 't' })).toEqual({ number: 30 });
    expect(github.creationIds().viewer).toEqual({ id: 'U' });
    expect(JSON.parse(calls[1].options.input).variables.project).toBe(6);
  });

  it('adiciona o item ao Project 6 e preenche campo de opção e numérico', () => {
    const { run, calls } = fakeRun({
      'project item-add': { stdout: '{"id":"ITEM"}' },
      'project view': { stdout: '{"id":"PROJ"}' },
      'project field-list': { stdout: JSON.stringify(FIELDS) },
    });
    const github = createGitHub(run);
    expect(github.addProjectItem('https://x/issues/1')).toBe('ITEM');
    github.setProjectFields('ITEM', { Status: 'In Progress', Estimate: 5 });
    const edits = calls
      .filter((call) => call.args[1] === 'item-edit')
      .map((call) => call.args.slice(-2));
    expect(edits).toEqual([
      ['--single-select-option-id', 'O-progress'],
      ['--number', '5'],
    ]);
    expect(calls[0].args).toContain('--owner');
  });

  it('recusa campo ou opção que o Project não tem', () => {
    const github = createGitHub(
      fakeRun({
        'project view': { stdout: '{"id":"PROJ"}' },
        'project field-list': { stdout: JSON.stringify(FIELDS) },
      }).run,
    );
    expect(() => github.setProjectFields('ITEM', { Priority: 'P1' })).toThrow(
      'não tem o campo Priority',
    );
    expect(() => github.setProjectFields('ITEM', { Status: 'Done' })).toThrow(
      'não tem a opção Done',
    );
  });
});
