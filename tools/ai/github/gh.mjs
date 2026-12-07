import { execFileSync } from 'node:child_process';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import { PROJECT, REPO } from './tracking.mjs';

export const ROOT = path.resolve(
  path.dirname(fileURLToPath(import.meta.url)),
  '../../..',
);

const [OWNER, NAME] = REPO.split('/');

const SUBCOMMANDS = new Map([
  ['api', null],
  ['issue', new Set(['view'])],
  ['pr', new Set(['create', 'view'])],
  ['project', new Set(['view', 'field-list', 'item-add', 'item-edit'])],
  ['repo', new Set(['view'])],
]);

const FLAGS = new Set([
  '-R',
  '--assignee',
  '--base',
  '--body-file',
  '--draft',
  '--field-id',
  '--format',
  '--head',
  '--id',
  '--input',
  '--jq',
  '--json',
  '--label',
  '--method',
  '--milestone',
  '--number',
  '--owner',
  '--paginate',
  '--project-id',
  '--single-select-option-id',
  '--title',
  '--url',
]);

const STDIN = '-';
const CONTROL_CHARACTER = /\p{Cc}/u;

function isSafeValue(value) {
  return (
    value === STDIN ||
    (value.length > 0 &&
      !value.startsWith('-') &&
      !CONTROL_CHARACTER.test(value))
  );
}

function assertSafeToken(token) {
  if (token.startsWith('-') && token !== STDIN) {
    if (!FLAGS.has(token)) throw new Error(`flag fora da lista: ${token}`);
    return;
  }
  if (!isSafeValue(token)) throw new Error(`argumento recusado: ${token}`);
}

/**
 * Confere os argumentos antes de chamar o `gh`: subcomando e flag só da lista
 * de permissão, e valor sem `-` no começo nem caractere de controle (texto
 * livre, como corpo de issue ou de comentário, vai pelo stdin).
 */
export function assertSafeArgs(args) {
  const [command, subcommand] = args;
  if (!SUBCOMMANDS.has(command)) {
    throw new Error(`subcomando do gh fora da lista: ${command}`);
  }
  const allowed = SUBCOMMANDS.get(command);
  if (allowed && !allowed.has(subcommand)) {
    throw new Error(`subcomando do gh fora da lista: ${command} ${subcommand}`);
  }
  for (const token of args.slice(1)) assertSafeToken(String(token));
}

/**
 * Roda o programa sem shell, com os argumentos em lista.
 */
export function runCommand(bin, args, { input, cwd } = {}) {
  try {
    const stdout = execFileSync(bin, args, {
      input,
      cwd,
      encoding: 'utf8',
      maxBuffer: 64 * 1024 * 1024,
      stdio: ['pipe', 'pipe', 'pipe'],
    });
    return { status: 0, stdout, stderr: '' };
  } catch (error) {
    if (typeof error.status !== 'number') {
      throw new Error(`${bin}: ${error.message}`);
    }
    return {
      status: error.status,
      stdout: error.stdout ?? '',
      stderr: error.stderr ?? '',
    };
  }
}

function failure(args, { stdout, stderr }) {
  const detail = (stderr || stdout).trim();
  return new Error(`gh ${args.slice(0, 2).join(' ')} falhou: ${detail}`);
}

function findField(fields, name) {
  const field = fields.find((candidate) => candidate.name === name);
  if (!field) {
    throw new Error(`o Project ${PROJECT.number} não tem o campo ${name}`);
  }
  return field;
}

function fieldValueArgs(field, value) {
  if (!field.options) return ['--number', String(value)];
  const option = field.options.find((candidate) => candidate.name === value);
  if (!option) {
    throw new Error(`o campo ${field.name} não tem a opção ${value}`);
  }
  return ['--single-select-option-id', option.id];
}

function projectOperations(gh, graphql) {
  const projectArgs = [String(PROJECT.number), '--owner', PROJECT.owner];
  const json = (args) => JSON.parse(gh([...args, '--format', 'json']));

  const projectId = () => json(['project', 'view', ...projectArgs]).id;
  const projectFields = () =>
    json(['project', 'field-list', ...projectArgs]).fields;

  return {
    projectId,
    createStatusUpdate(input) {
      return graphql(
        'mutation($input:CreateProjectV2StatusUpdateInput!){createProjectV2StatusUpdate(input:$input){statusUpdate{id status startDate targetDate}}}',
        { input: { projectId: projectId(), ...input } },
      ).createProjectV2StatusUpdate.statusUpdate;
    },
    addProjectItem: (url) =>
      json(['project', 'item-add', ...projectArgs, '--url', url]).id,
    setProjectFields(itemId, values) {
      const id = projectId();
      const fields = projectFields();
      for (const [name, value] of Object.entries(values)) {
        const field = findField(fields, name);
        gh([
          'project',
          'item-edit',
          '--project-id',
          id,
          '--id',
          itemId,
          '--field-id',
          field.id,
          ...fieldValueArgs(field, value),
        ]);
      }
    },
  };
}

function issueOperations(graphql) {
  return {
    issueNodeId(number) {
      const data = graphql(
        'query($owner:String!,$name:String!,$number:Int!){repository(owner:$owner,name:$name){issue(number:$number){id}}}',
        { owner: OWNER, name: NAME, number },
      );
      const id = data.repository.issue?.id;
      if (!id) throw new Error(`a issue #${number} não existe em ${REPO}`);
      return id;
    },
    addBlockedBy(issueId, blockingIssueId) {
      graphql(
        'mutation($issue:ID!,$blocking:ID!){addBlockedBy(input:{issueId:$issue,blockingIssueId:$blocking}){issue{number}}}',
        { issue: issueId, blocking: blockingIssueId },
      );
    },
    createIssue(input) {
      return graphql(
        'mutation($input:CreateIssueInput!){createIssue(input:$input){issue{id number url projectItems(first:10){nodes{id project{id}}}}}}',
        { input },
      ).createIssue.issue;
    },
    creationIds() {
      return graphql(
        `query($owner:String!,$name:String!,$projectOwner:String!,$project:Int!){
          viewer{id}
          repository(owner:$owner,name:$name){
            id
            issueTypes(first:20){nodes{id name}}
            labels(first:100){nodes{id name}}
            milestones(first:100,states:[OPEN]){nodes{id title}}
          }
          user(login:$projectOwner){projectV2(number:$project){id}}
        }`,
        {
          owner: OWNER,
          name: NAME,
          projectOwner: PROJECT.owner,
          project: PROJECT.number,
        },
      );
    },
  };
}

/**
 * Operações no GitHub pelo `gh`, com o executor injetável para os testes.
 * @param {typeof runCommand} run
 */
export function createGitHub(run = runCommand) {
  const gh = (args, options) => {
    assertSafeArgs(args);
    const result = run('gh', args, options);
    if (result.status !== 0) throw failure(args, result);
    return result.stdout.trim();
  };
  const graphql = (query, variables) => {
    const output = gh(['api', 'graphql', '--input', '-'], {
      input: JSON.stringify({ query, variables }),
    });
    const { data, errors } = JSON.parse(output);
    if (errors?.length) {
      throw new Error(errors.map((error) => error.message).join('; '));
    }
    return data;
  };
  return {
    gh,
    graphql,
    ...projectOperations(gh, graphql),
    ...issueOperations(graphql),
  };
}
