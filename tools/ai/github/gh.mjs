import { spawnSync } from 'node:child_process';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import { PROJECT, REPO } from './tracking.mjs';

export const ROOT = path.resolve(
  path.dirname(fileURLToPath(import.meta.url)),
  '../../..',
);

const [OWNER, NAME] = REPO.split('/');
const REPOSITORY = { owner: OWNER, name: NAME };

// WHY: a linha de comando do gh leva só estas constantes; todo valor (título,
// corpo, labels, IDs) vai no JSON da requisição, pelo stdin.
const GRAPHQL_COMMAND = Object.freeze(['api', 'graphql', '--input', '-']);

/**
 * Título com que o PR nasce no `gh pr create`; o título pedido entra logo
 * depois, pelo `updatePullRequest` com o JSON no stdin.
 */
export const PROVISIONAL_TITLE =
  'PR em criação: o título final entra em seguida';

// WHY: a rule global do mantenedor exige criar PR só pelo `gh pr create
// --assignee @me`; nenhum valor recebido entra aqui, só constantes, a branch
// do git, a base declarada pelo GitHub e o arquivo que o próprio script cria.
const PR_CREATE_COMMAND = Object.freeze([
  'pr',
  'create',
  '--repo',
  REPO,
  '--assignee',
  '@me',
  '--title',
  PROVISIONAL_TITLE,
]);

const ISSUE_PROGRESS = `id number state status{name} parent{number}
    projectItems(first:20){nodes{id project{number}
      status:fieldValueByName(name:"Status"){...on ProjectV2ItemFieldSingleSelectValue{name}}
      startDate:fieldValueByName(name:"Start date"){...on ProjectV2ItemFieldDateValue{date}}
    }}`;

const QUERIES = {
  issueId:
    'query($owner:String!,$name:String!,$number:Int!){repository(owner:$owner,name:$name){issue(number:$number){id}}}',
  issue: `query($owner:String!,$name:String!,$number:Int!){repository(owner:$owner,name:$name){issue(number:$number){
    id state issueType{name} milestone{id title}
    labels(first:50){nodes{id name}} assignees(first:20){nodes{login}} comments(first:100){nodes{id body}}
  }}}`,
  issueProgress: `query($owner:String!,$name:String!,$number:Int!){repository(owner:$owner,name:$name){issue(number:$number){${ISSUE_PROGRESS}}}}`,
  openIssues: `query($owner:String!,$name:String!,$after:String){repository(owner:$owner,name:$name){
    issues(first:100,after:$after,states:[OPEN]){pageInfo{hasNextPage endCursor} nodes{${ISSUE_PROGRESS}}}
  }}`,
  issueStatuses:
    'query($owner:String!,$name:String!){repository(owner:$owner,name:$name){planningStatuses(first:50){nodes{id name}}}}',
  pullRequest: `query($owner:String!,$name:String!,$number:Int!){repository(owner:$owner,name:$name){pullRequest(number:$number){
    id title body headRefName author{login __typename} milestone{title}
    labels(first:50){nodes{name}} assignees(first:20){nodes{login}}
  }}}`,
  repository: `query($owner:String!,$name:String!){viewer{id} repository(owner:$owner,name:$name){
    id defaultBranchRef{name} labels(first:100){nodes{id name}}
  }}`,
  creation: `query($owner:String!,$name:String!,$projectOwner:String!,$project:Int!){
    viewer{id}
    repository(owner:$owner,name:$name){
      id issueTypes(first:20){nodes{id name}} labels(first:100){nodes{id name}}
      milestones(first:100,states:[OPEN]){nodes{id title issues(states:[OPEN]){totalCount}}}
    }
    user(login:$projectOwner){projectV2(number:$project){id}}
  }`,
  project: `query($projectOwner:String!,$project:Int!){user(login:$projectOwner){projectV2(number:$project){
    id fields(first:50){nodes{...on ProjectV2FieldCommon{id name dataType} ...on ProjectV2SingleSelectField{options{id name}}}}
  }}}`,
};

const MUTATIONS = {
  createIssue:
    'mutation($input:CreateIssueInput!){createIssue(input:$input){issue{id number url projectItems(first:10){nodes{id project{id}}}}}}',
  setIssueStatus:
    'mutation($input:SetIssueStatusInput!){setIssueStatus(input:$input){issue{number}}}',
  addBlockedBy:
    'mutation($input:AddBlockedByInput!){addBlockedBy(input:$input){issue{number}}}',
  addProjectItem:
    'mutation($input:AddProjectV2ItemByIdInput!){addProjectV2ItemById(input:$input){item{id}}}',
  setProjectField:
    'mutation($input:UpdateProjectV2ItemFieldValueInput!){updateProjectV2ItemFieldValue(input:$input){projectV2Item{id}}}',
  createStatusUpdate:
    'mutation($input:CreateProjectV2StatusUpdateInput!){createProjectV2StatusUpdate(input:$input){statusUpdate{id status startDate targetDate}}}',
  addLabels:
    'mutation($input:AddLabelsToLabelableInput!){addLabelsToLabelable(input:$input){clientMutationId}}',
  updatePullRequest:
    'mutation($input:UpdatePullRequestInput!){updatePullRequest(input:$input){pullRequest{id}}}',
  addComment:
    'mutation($input:AddCommentInput!){addComment(input:$input){clientMutationId}}',
  updateComment:
    'mutation($input:UpdateIssueCommentInput!){updateIssueComment(input:$input){clientMutationId}}',
};

/**
 * Roda o programa sem shell, com os argumentos em lista.
 */
export function runCommand(bin, args, { input, cwd } = {}) {
  const result = spawnSync(bin, args, {
    input,
    cwd,
    encoding: 'utf8',
    maxBuffer: 64 * 1024 * 1024,
    stdio: ['pipe', 'pipe', 'pipe'],
  });
  if (result.error) {
    throw new Error(`${bin}: ${result.error.message}`);
  }
  if (result.signal) {
    throw new Error(`${bin}: encerrado pelo sinal ${result.signal}`);
  }
  return {
    status: result.status,
    stdout: result.stdout,
    stderr: result.stderr,
  };
}

function parseJson(text) {
  try {
    return JSON.parse(text);
  } catch {
    return null;
  }
}

function graphqlData({ status, stdout, stderr }) {
  const response = parseJson(stdout);
  const errors = response?.errors ?? [];
  if (errors.length > 0) {
    throw new Error(errors.map((error) => error.message).join('; '));
  }
  if (status !== 0 || !response) {
    throw new Error(`gh api graphql falhou: ${(stderr || stdout).trim()}`);
  }
  return response.data;
}

function findField(fields, name) {
  const field = fields.find((candidate) => candidate.name === name);
  if (!field) {
    throw new Error(`o Project ${PROJECT.number} não tem o campo ${name}`);
  }
  return field;
}

function fieldValue(field, value) {
  if (field.dataType === 'DATE') return { date: value };
  if (!field.options) return { number: Number(value) };
  const option = field.options.find((candidate) => candidate.name === value);
  if (!option) {
    throw new Error(`o campo ${field.name} não tem a opção ${value}`);
  }
  return { singleSelectOptionId: option.id };
}

function projectOperations(graphql) {
  let cached;
  const project = () => {
    cached ??= graphql(QUERIES.project, {
      projectOwner: PROJECT.owner,
      project: PROJECT.number,
    }).user?.projectV2;
    if (!cached)
      throw new Error(`o Project ${PROJECT.number} não foi encontrado`);
    return cached;
  };

  return {
    addProjectItem: (contentId) =>
      graphql(MUTATIONS.addProjectItem, {
        input: { projectId: project().id, contentId },
      }).addProjectV2ItemById.item.id,
    setProjectFields(itemId, values) {
      const { id, fields } = project();
      for (const [name, value] of Object.entries(values)) {
        const field = findField(fields.nodes, name);
        graphql(MUTATIONS.setProjectField, {
          input: {
            projectId: id,
            itemId,
            fieldId: field.id,
            value: fieldValue(field, value),
          },
        });
      }
    },
    createStatusUpdate: (input) =>
      graphql(MUTATIONS.createStatusUpdate, {
        input: { projectId: project().id, ...input },
      }).createProjectV2StatusUpdate.statusUpdate,
  };
}

function repositoryQuery(graphql, query, number, kind) {
  const node = graphql(query, { ...REPOSITORY, number }).repository[kind];
  if (!node) throw new Error(`#${number} não existe em ${REPO}`);
  return node;
}

function progressOf(issue) {
  const item = issue.projectItems.nodes.find(
    (candidate) => candidate.project.number === PROJECT.number,
  );
  return {
    id: issue.id,
    number: issue.number,
    state: issue.state,
    status: issue.status?.name ?? null,
    parent: issue.parent?.number ?? null,
    item: item
      ? {
          id: item.id,
          status: item.status?.name ?? null,
          startDate: item.startDate?.date ?? null,
        }
      : null,
  };
}

function openIssuesProgress(graphql) {
  const found = [];
  let after = null;
  do {
    const { nodes, pageInfo } = graphql(QUERIES.openIssues, {
      ...REPOSITORY,
      after,
    }).repository.issues;
    found.push(...nodes.map(progressOf));
    after = pageInfo.hasNextPage ? pageInfo.endCursor : null;
  } while (after);
  return found;
}

function readOperations(graphql) {
  return {
    readOpenIssuesProgress: () => openIssuesProgress(graphql),
    readIssueProgress: (number) =>
      progressOf(
        repositoryQuery(graphql, QUERIES.issueProgress, number, 'issue'),
      ),
    issueNodeId: (number) =>
      repositoryQuery(graphql, QUERIES.issueId, number, 'issue').id,
    readIssue: (number) =>
      repositoryQuery(graphql, QUERIES.issue, number, 'issue'),
    readPullRequest: (number) =>
      repositoryQuery(graphql, QUERIES.pullRequest, number, 'pullRequest'),
    repositoryInfo: () => graphql(QUERIES.repository, REPOSITORY),
    creationIds: () =>
      graphql(QUERIES.creation, {
        ...REPOSITORY,
        projectOwner: PROJECT.owner,
        project: PROJECT.number,
      }),
  };
}

function issueStatusOperation(graphql) {
  let statuses;
  return (issueId, name) => {
    statuses ??= graphql(QUERIES.issueStatuses, REPOSITORY).repository
      .planningStatuses.nodes;
    const status = statuses.find((candidate) => candidate.name === name);
    if (!status) throw new Error(`a issue não tem o Status ${name}`);
    graphql(MUTATIONS.setIssueStatus, {
      input: { issueId, statusId: status.id },
    });
  };
}

function writeOperations(graphql) {
  const mutate = (mutation, input) => graphql(MUTATIONS[mutation], { input });
  return {
    setIssueStatus: issueStatusOperation(graphql),
    createIssue: (input) => mutate('createIssue', input).createIssue.issue,
    addBlockedBy: (issueId, blockingIssueId) =>
      mutate('addBlockedBy', { issueId, blockingIssueId }),
    addLabels: (labelableId, labelIds) =>
      mutate('addLabels', { labelableId, labelIds }),
    updatePullRequest: (pullRequestId, fields) =>
      mutate('updatePullRequest', { pullRequestId, ...fields }),
    addComment: (subjectId, body) => mutate('addComment', { subjectId, body }),
    updateComment: (id, body) => mutate('updateComment', { id, body }),
  };
}

/**
 * Operações no GitHub pela API GraphQL, com a requisição no stdin do `gh`, e a
 * criação de PR pelo `gh pr create`; o executor é injetável para os testes.
 * @param {typeof runCommand} run
 */
export function createGitHub(run = runCommand) {
  const graphql = (query, variables = {}) =>
    graphqlData(
      run('gh', GRAPHQL_COMMAND, {
        input: JSON.stringify({ query, variables }),
      }),
    );
  const openPullRequest = ({ base, head, bodyFile, draft }) => {
    const args = [
      ...PR_CREATE_COMMAND,
      '--base',
      base,
      '--head',
      head,
      '--body-file',
      bodyFile,
      ...(draft ? ['--draft'] : []),
    ];
    const { status, stdout, stderr } = run('gh', args);
    if (status !== 0) {
      throw new Error(`gh pr create falhou: ${(stderr || stdout).trim()}`);
    }
    return stdout.trim().split('\n').at(-1);
  };
  return {
    graphql,
    openPullRequest,
    ...projectOperations(graphql),
    ...readOperations(graphql),
    ...writeOperations(graphql),
  };
}
