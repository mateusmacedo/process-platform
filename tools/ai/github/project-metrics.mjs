#!/usr/bin/env node
import { defaultDeps, isMain, parseCli } from './cli.mjs';
import { normalizePullRequest } from './metrics-fetch.mjs';
import { earliest, hoursBetween, round, toTime } from './metrics-time.mjs';
import { formatProblems, PROJECT, SURVEY_LABEL } from './tracking.mjs';

export const FIELD_NAMES = {
  cycle: 'Cycle time (h)',
  lead: 'Lead time (h)',
  review: 'Tempo até a revisão (h)',
};
const NUMBER_TYPE = 'NUMBER';

const OPTIONS = {
  'dry-run': { type: 'boolean', default: false },
  help: { type: 'boolean', default: false },
};

export const USAGE = `Uso: node tools/ai/github/project-metrics.mjs [--dry-run]

Grava nos itens de issue do Project ${PROJECT.number} os campos numéricos ${Object.values(FIELD_NAMES).join(', ')},
para os gráficos dos Insights (cria os campos que faltarem). Roda com o gh
autenticado de quem mantém o Project (escopo "project"); não usa token no
repositório. Só grava o que mudou: rodar de novo não altera nada.
--dry-run  mostra os campos a criar e os valores a gravar, sem escrever.`;

const PROJECT_QUERY = `query($owner:String!,$number:Int!){
  user(login:$owner){projectV2(number:$number){
    id
    fields(first:50){nodes{... on ProjectV2FieldCommon{id name dataType}}}
  }}
}`;

const PULL_REQUEST_FIELDS = `number createdAt mergedAt
  commits(first:100){nodes{commit{authoredDate}}}
  reviews(first:20){nodes{submittedAt author{login __typename}}}`;

const CURRENT_VALUE = '... on ProjectV2ItemFieldNumberValue{number}';

const ITEMS_QUERY = `query($project:ID!,$cycle:String!,$lead:String!,$review:String!,$cursor:String){
  node(id:$project){... on ProjectV2{
    items(first:50,after:$cursor){
      pageInfo{hasNextPage endCursor}
      nodes{
        id
        cycle:fieldValueByName(name:$cycle){${CURRENT_VALUE}}
        lead:fieldValueByName(name:$lead){${CURRENT_VALUE}}
        review:fieldValueByName(name:$review){${CURRENT_VALUE}}
        content{__typename ... on Issue{
          number createdAt closedAt
          labels(first:20){nodes{name}}
          closedByPullRequestsReferences(first:5,includeClosedPrs:true){nodes{${PULL_REQUEST_FIELDS}}}
        }}
      }
    }
  }}
}`;

const CREATE_FIELD =
  'mutation($input:CreateProjectV2FieldInput!){createProjectV2Field(input:$input){projectV2Field{... on ProjectV2Field{id name dataType}}}}';
const SET_VALUE =
  'mutation($input:UpdateProjectV2ItemFieldValueInput!){updateProjectV2ItemFieldValue(input:$input){projectV2Item{id}}}';

const MAX_PAGES = 50;

/**
 * Os três tempos da issue concluída, em horas com uma casa (`null` sem o fim do
 * intervalo): lead time, do pedido ao fechamento; cycle time, do primeiro commit
 * do PR que a fechou (ou da issue, se veio depois) ao fechamento; tempo até a
 * revisão, da criação desse PR à primeira revisão.
 */
export function issueTimings(issue) {
  if (!issue.closedAt) return { cycle: null, lead: null, review: null };
  const merged = issue.closedBy
    .filter((pr) => pr.mergedAt)
    .toSorted((a, b) => toTime(a.createdAt) - toTime(b.createdAt));
  const firstCommit = earliest(
    merged.map((pr) => pr.firstCommitAt).filter(Boolean),
  );
  const reviewed = merged[0]?.firstReviewAt
    ? Math.max(0, hoursBetween(merged[0].createdAt, merged[0].firstReviewAt))
    : null;
  const lead = hoursBetween(issue.createdAt, issue.closedAt);
  const sinceFirstCommit = firstCommit
    ? hoursBetween(firstCommit, issue.closedAt)
    : null;
  return {
    cycle:
      sinceFirstCommit === null
        ? null
        : round(Math.min(sinceFirstCommit, lead)),
    lead: round(lead),
    review: round(reviewed),
  };
}

function readProject(github) {
  const project = github.graphql(PROJECT_QUERY, {
    owner: PROJECT.owner,
    number: PROJECT.number,
  }).user?.projectV2;
  if (!project)
    throw new Error(`o Project ${PROJECT.number} não foi encontrado`);
  return {
    id: project.id,
    fields: new Map(project.fields.nodes.map((f) => [f.name, f])),
  };
}

function readItems(github, projectId) {
  const items = [];
  let cursor = null;
  for (let page = 0; page < MAX_PAGES; page += 1) {
    const { items: connection } = github.graphql(ITEMS_QUERY, {
      project: projectId,
      cursor,
      ...FIELD_NAMES,
    }).node;
    items.push(...connection.nodes);
    if (!connection.pageInfo.hasNextPage) return items;
    cursor = connection.pageInfo.endCursor;
  }
  throw new Error(`mais de ${MAX_PAGES} páginas de itens no Project`);
}

function issueItem(node) {
  const { content } = node;
  return {
    itemId: node.id,
    number: content.number,
    timings: issueTimings({
      createdAt: content.createdAt,
      closedAt: content.closedAt,
      closedBy:
        content.closedByPullRequestsReferences.nodes.map(normalizePullRequest),
    }),
    current: {
      cycle: node.cycle?.number ?? null,
      lead: node.lead?.number ?? null,
      review: node.review?.number ?? null,
    },
  };
}

/**
 * O que gravar: só os tempos já calculados e diferentes do valor atual do
 * campo; é isso que faz a segunda execução não alterar nada.
 */
function isWorkIssue(node) {
  if (node.content?.__typename !== 'Issue') return false;
  const labels = node.content.labels?.nodes ?? [];
  return !labels.some((label) => label.name === SURVEY_LABEL);
}

export function planWrites(nodes) {
  const writes = [];
  let unchanged = 0;
  let pending = 0;
  for (const node of nodes.filter(isWorkIssue)) {
    const item = issueItem(node);
    const known = Object.keys(FIELD_NAMES).filter(
      (key) => item.timings[key] !== null,
    );
    const changes = known
      .filter((key) => item.timings[key] !== item.current[key])
      .map((key) => ({ name: FIELD_NAMES[key], value: item.timings[key] }));
    if (changes.length > 0) {
      writes.push({ itemId: item.itemId, number: item.number, changes });
    } else if (known.length > 0) {
      unchanged += 1;
    } else {
      pending += 1;
    }
  }
  return { writes, unchanged, pending };
}

function fieldProblems(fields) {
  return Object.values(FIELD_NAMES)
    .filter(
      (name) => fields.has(name) && fields.get(name).dataType !== NUMBER_TYPE,
    )
    .map(
      (name) =>
        `o campo ${name} existe, mas não é numérico (${fields.get(name).dataType})`,
    );
}

function ensureFields(github, project) {
  const ids = new Map();
  for (const name of Object.values(FIELD_NAMES)) {
    const known = project.fields.get(name);
    ids.set(
      name,
      known?.id ??
        github.graphql(CREATE_FIELD, {
          input: { projectId: project.id, dataType: NUMBER_TYPE, name },
        }).createProjectV2Field.projectV2Field.id,
    );
  }
  return ids;
}

function applyWrites(github, project, fieldIds, writes) {
  for (const { itemId, changes } of writes) {
    for (const { name, value } of changes) {
      github.graphql(SET_VALUE, {
        input: {
          projectId: project.id,
          itemId,
          fieldId: fieldIds.get(name),
          value: { number: value },
        },
      });
    }
  }
}

function execute(github, dryRun) {
  const project = readProject(github);
  const problems = fieldProblems(project.fields);
  if (problems.length > 0) return { problems };
  const { writes, unchanged, pending } = planWrites(
    readItems(github, project.id),
  );
  const missing = Object.values(FIELD_NAMES).filter(
    (name) => !project.fields.has(name),
  );
  if (!dryRun) {
    applyWrites(github, project, ensureFields(github, project), writes);
  }
  return { problems, missing, writes, unchanged, pending };
}

function describeChanges(changes) {
  return changes.map(({ name, value }) => `${name} = ${value}`).join('; ');
}

function summarizeRun({ missing, writes, unchanged, pending }, dryRun) {
  const lines = writes.map(
    ({ number, changes }) => `  #${number}: ${describeChanges(changes)}`,
  );
  return [
    `Project ${PROJECT.number}: ${dryRun ? 'simulação, nada foi gravado' : 'gravado'}.`,
    `Campos ${dryRun ? 'a criar' : 'criados'}: ${missing.join(', ') || 'nenhum'}.`,
    `Issues com valor ${dryRun ? 'a gravar' : 'gravado'}: ${writes.length}; já iguais: ${unchanged}; abertas ou sem tempo calculável: ${pending}.`,
    ...lines,
  ].join('\n');
}

export function main(argv, deps = defaultDeps()) {
  const { values, usageError } = parseCli(argv, OPTIONS);
  if (usageError) {
    deps.error(`${usageError}\n\n${USAGE}`);
    return 2;
  }
  if (values.help) {
    deps.log(USAGE);
    return 0;
  }
  try {
    const result = execute(deps.github, values['dry-run']);
    if (result.problems.length > 0) {
      deps.error(formatProblems('Nada foi gravado:', result.problems));
      return 2;
    }
    deps.log(summarizeRun(result, values['dry-run']));
    return 0;
  } catch (error) {
    deps.error(`Falha ao gravar os campos do Project: ${error.message}`);
    return 1;
  }
}

if (isMain(import.meta.url)) process.exitCode = main(process.argv.slice(2));
