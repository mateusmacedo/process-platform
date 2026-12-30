import { describe, expect, it } from 'vitest';

import { createGitHub, PROVISIONAL_TITLE, runCommand } from './gh.mjs';

const PROJECT_DATA = {
  user: {
    projectV2: {
      id: 'PROJ',
      fields: {
        nodes: [
          {
            id: 'F-status',
            name: 'Status',
            options: [
              { id: 'O-todo', name: 'Todo' },
              { id: 'O-progress', name: 'In Progress' },
            ],
          },
          { id: 'F-estimate', name: 'Estimate' },
          { id: 'F-start', name: 'Start date', dataType: 'DATE' },
        ],
      },
    },
  },
};

/**
 * `gh` falso: responde pela primeira palavra-chave da consulta que aparece
 * em `responses` e guarda cada requisição recebida pelo stdin.
 */
function fakeGh(responses = {}) {
  const requests = [];
  const run = (bin, args, options) => {
    const request = JSON.parse(options.input);
    requests.push({ bin, args, ...request });
    const key = Object.keys(responses).find((name) =>
      request.query.includes(name),
    );
    const response = key ? responses[key] : { data: {} };
    return { status: 0, stdout: JSON.stringify(response), stderr: '' };
  };
  return { run, requests };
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

  it('devolve a saída de quem termina bem', () => {
    expect(
      runCommand(process.execPath, ['-e', 'process.stdout.write("ok")']),
    ).toEqual({ status: 0, stdout: 'ok', stderr: '' });
  });

  it('lança quando o binário não existe', () => {
    expect(() => runCommand('binario-que-nao-existe-gh', [])).toThrow(
      'binario-que-nao-existe-gh',
    );
  });

  it('lança quando o processo morre por um sinal', () => {
    expect(() =>
      runCommand(process.execPath, [
        '-e',
        'process.kill(process.pid, "SIGTERM")',
      ]),
    ).toThrow('SIGTERM');
  });
});

describe('createGitHub', () => {
  it('chama o gh só com constantes e manda a requisição pelo stdin', () => {
    const { run, requests } = fakeGh({
      issue: { data: { repository: { issue: { id: 'I_1' } } } },
    });
    expect(createGitHub(run).issueNodeId(21)).toBe('I_1');
    expect(requests[0].bin).toBe('gh');
    expect(requests[0].args).toEqual(['api', 'graphql', '--input', '-']);
    expect(requests[0].variables).toEqual({
      owner: 'mateusmacedo',
      name: 'process-platform',
      number: 21,
    });
  });

  it('lança os erros do GraphQL e a falha sem resposta', () => {
    const withErrors = createGitHub(
      fakeGh({ addBlockedBy: { errors: [{ message: 'sem acesso' }] } }).run,
    );
    expect(() => withErrors.addBlockedBy('I_1', 'I_2')).toThrow('sem acesso');
    const broken = createGitHub(() => ({
      status: 1,
      stdout: '',
      stderr: 'HTTP 502\n',
    }));
    expect(() => broken.repositoryInfo()).toThrow(
      'gh api graphql falhou: HTTP 502',
    );
  });

  it('lança quando a issue ou o PR não existem', () => {
    const github = createGitHub(
      fakeGh({ repository: { data: { repository: { issue: null } } } }).run,
    );
    expect(() => github.readIssue(999)).toThrow('#999 não existe');
  });

  it('lê issue, PR, repositório e IDs da criação', () => {
    const { run, requests } = fakeGh({
      'pullRequest(number': {
        data: { repository: { pullRequest: { id: 'PR_1', title: 't' } } },
      },
      'issue(number': {
        data: { repository: { issue: { id: 'I_1', state: 'OPEN' } } },
      },
      issueTypes: { data: { viewer: { id: 'U' } } },
      defaultBranchRef: { data: { viewer: { id: 'U' } } },
    });
    const github = createGitHub(run);
    expect(github.readPullRequest(22)).toEqual({ id: 'PR_1', title: 't' });
    expect(github.readIssue(21)).toEqual({ id: 'I_1', state: 'OPEN' });
    expect(github.creationIds().viewer).toEqual({ id: 'U' });
    expect(github.repositoryInfo().viewer).toEqual({ id: 'U' });
    expect(requests[2].variables.project).toBe(6);
  });

  it('pede as issues abertas de cada milestone na criação', () => {
    const { run, requests } = fakeGh();
    createGitHub(run).creationIds();
    expect(requests[0].query).toContain('issues(states:[OPEN]){totalCount}');
  });

  it('manda cada mutation com o input pelo stdin', () => {
    const { run, requests } = fakeGh({
      createIssue: { data: { createIssue: { issue: { number: 30 } } } },
    });
    const github = createGitHub(run);
    expect(github.createIssue({ title: 't' })).toEqual({ number: 30 });
    github.addLabels('PR', ['L']);
    github.updatePullRequest('PR', { title: 'novo', milestoneId: 'M' });
    github.addComment('I', 'texto');
    github.updateComment('C', 'texto novo');
    expect(requests.map((request) => request.variables.input)).toEqual([
      { title: 't' },
      { labelableId: 'PR', labelIds: ['L'] },
      { pullRequestId: 'PR', title: 'novo', milestoneId: 'M' },
      { subjectId: 'I', body: 'texto' },
      { id: 'C', body: 'texto novo' },
    ]);
  });

  it('cria o PR pelo gh pr create com título provisório e assignee @me', () => {
    const calls = [];
    const github = createGitHub((bin, args, options) => {
      calls.push({ bin, args, options });
      return {
        status: 0,
        stdout: 'Creating pull request\nhttps://github.com/o/r/pull/40\n',
        stderr: '',
      };
    });
    expect(
      github.openPullRequest({
        base: 'main',
        head: 'chore/GH-21-x',
        bodyFile: '/tmp/pr-create-a/corpo.md',
        draft: true,
      }),
    ).toBe('https://github.com/o/r/pull/40');
    expect(calls[0].args).toEqual([
      'pr',
      'create',
      '--repo',
      'mateusmacedo/process-platform',
      '--assignee',
      '@me',
      '--title',
      PROVISIONAL_TITLE,
      '--base',
      'main',
      '--head',
      'chore/GH-21-x',
      '--body-file',
      '/tmp/pr-create-a/corpo.md',
      '--draft',
    ]);
    expect(calls[0].options).toBeUndefined();
  });

  it('lança quando o gh pr create falha', () => {
    const github = createGitHub(() => ({
      status: 1,
      stdout: '',
      stderr: 'a branch não existe no remoto\n',
    }));
    expect(() =>
      github.openPullRequest({ base: 'main', head: 'x', bodyFile: 'f' }),
    ).toThrow('gh pr create falhou: a branch não existe no remoto');
  });

  it('grava campo de data no Project', () => {
    const { run, requests } = fakeGh({
      'fields(first': { data: PROJECT_DATA },
    });
    createGitHub(run).setProjectFields('ITEM', { 'Start date': '2026-12-30' });
    expect(requests.at(-1).variables.input).toEqual({
      projectId: 'PROJ',
      itemId: 'ITEM',
      fieldId: 'F-start',
      value: { date: '2026-12-30' },
    });
  });

  it('lê o andamento da issue só no Project do repositório', () => {
    const issueWith = (issue) => ({ data: { repository: { issue } } });
    const progressOf = (issue) =>
      createGitHub(
        fakeGh({ 'issue(number': issueWith(issue) }).run,
      ).readIssueProgress(326);
    const item = (number, status, date) => ({
      id: `ITEM-${number}`,
      project: { number },
      status: status && { name: status },
      startDate: date && { date },
    });

    expect(
      progressOf({
        id: 'I_326',
        number: 326,
        state: 'OPEN',
        status: { name: 'Todo' },
        parent: { number: 313 },
        projectItems: {
          nodes: [item(1, 'Done', null), item(6, 'Todo', '2026-12-30')],
        },
      }),
    ).toEqual({
      id: 'I_326',
      number: 326,
      state: 'OPEN',
      status: 'Todo',
      parent: 313,
      item: { id: 'ITEM-6', status: 'Todo', startDate: '2026-12-30' },
    });
    expect(
      progressOf({
        state: 'OPEN',
        parent: null,
        projectItems: { nodes: [item(6, null, null)] },
      }).item,
    ).toEqual({ id: 'ITEM-6', status: null, startDate: null });
    expect(
      progressOf({ state: 'OPEN', parent: null, projectItems: { nodes: [] } })
        .item,
    ).toBeNull();
  });

  it('grava o Status da própria issue pelo nome', () => {
    const { run, requests } = fakeGh({
      planningStatuses: {
        data: {
          repository: {
            planningStatuses: { nodes: [{ id: 'S-4', name: 'In progress' }] },
          },
        },
      },
      setIssueStatus: { data: { setIssueStatus: { issue: { number: 1 } } } },
    });
    const github = createGitHub(run);

    github.setIssueStatus('I_1', 'In progress');

    expect(requests.at(-1).variables.input).toEqual({
      issueId: 'I_1',
      statusId: 'S-4',
    });
    expect(() => github.setIssueStatus('I_1', 'Parada')).toThrow(
      'a issue não tem o Status Parada',
    );
  });

  it('lê todas as páginas das issues abertas', () => {
    const pageOf = (number, endCursor) => ({
      pageInfo: { hasNextPage: endCursor !== null, endCursor },
      nodes: [
        {
          number,
          status: { name: 'Todo' },
          parent: null,
          projectItems: { nodes: [] },
        },
      ],
    });
    const cursors = [];
    const run = (_bin, _args, options) => {
      const { variables } = JSON.parse(options.input);
      cursors.push(variables.after);
      const issues = variables.after ? pageOf(2, null) : pageOf(1, 'C1');
      return {
        status: 0,
        stdout: JSON.stringify({ data: { repository: { issues } } }),
        stderr: '',
      };
    };

    const found = createGitHub(run).readOpenIssuesProgress();

    expect(found.map((issue) => issue.number)).toEqual([1, 2]);
    expect(cursors).toEqual([null, 'C1']);
  });

  it('adiciona o item ao Project 6 e preenche campo de opção e numérico', () => {
    const { run, requests } = fakeGh({
      'fields(first': { data: PROJECT_DATA },
      addProjectV2ItemById: {
        data: { addProjectV2ItemById: { item: { id: 'ITEM' } } },
      },
      createProjectV2StatusUpdate: {
        data: {
          createProjectV2StatusUpdate: { statusUpdate: { id: 'S' } },
        },
      },
    });
    const github = createGitHub(run);
    expect(github.addProjectItem('I_1')).toBe('ITEM');
    github.setProjectFields('ITEM', { Status: 'In Progress', Estimate: 5 });
    expect(github.createStatusUpdate({ status: 'ON_TRACK' })).toEqual({
      id: 'S',
    });
    const inputs = requests
      .map((request) => request.variables.input)
      .filter(Boolean);
    expect(inputs).toEqual([
      { projectId: 'PROJ', contentId: 'I_1' },
      {
        projectId: 'PROJ',
        itemId: 'ITEM',
        fieldId: 'F-status',
        value: { singleSelectOptionId: 'O-progress' },
      },
      {
        projectId: 'PROJ',
        itemId: 'ITEM',
        fieldId: 'F-estimate',
        value: { number: 5 },
      },
      { projectId: 'PROJ', status: 'ON_TRACK' },
    ]);
    const projectQueries = requests.filter((request) =>
      request.query.includes('fields(first'),
    );
    expect(projectQueries).toHaveLength(1);
  });

  it('recusa campo, opção ou Project que não existem', () => {
    const github = createGitHub(
      fakeGh({ 'fields(first': { data: PROJECT_DATA } }).run,
    );
    expect(() => github.setProjectFields('ITEM', { Priority: 'P1' })).toThrow(
      'não tem o campo Priority',
    );
    expect(() => github.setProjectFields('ITEM', { Status: 'Done' })).toThrow(
      'não tem a opção Done',
    );
    const missing = createGitHub(
      fakeGh({ 'fields(first': { data: { user: null } } }).run,
    );
    expect(() => missing.addProjectItem('I_1')).toThrow(
      'o Project 6 não foi encontrado',
    );
  });
});
