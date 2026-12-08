import { REPORT_TITLE } from './metrics-render.mjs';
import { REPO } from './tracking.mjs';

const [OWNER, NAME] = REPO.split('/');
const REPOSITORY = { owner: OWNER, name: NAME };
export const REPORT_LABELS = ['Docs', 'area:ci'];
export const REPORT_ISSUE_TYPE = 'Task';

const FIND_QUERY = `query($search:String!){
  search(query:$search,type:ISSUE,first:20){nodes{... on Issue{id number url title}}}
}`;

const CREATION_QUERY = `query($owner:String!,$name:String!){
  repository(owner:$owner,name:$name){
    id
    issueTypes(first:20){nodes{id name}}
    labels(first:100){nodes{id name}}
    milestones(first:100,states:OPEN,orderBy:{field:DUE_DATE,direction:ASC}){nodes{id title dueOn}}
  }
  user(login:$owner){id}
}`;

const CREATE_ISSUE =
  'mutation($input:CreateIssueInput!){createIssue(input:$input){issue{id number url}}}';
const UPDATE_ISSUE =
  'mutation($input:UpdateIssueInput!){updateIssue(input:$input){issue{id number url}}}';
const PIN_ISSUE =
  'mutation($input:PinIssueInput!){pinIssue(input:$input){issue{id}}}';

/**
 * A issue fixada que guarda o relatório: a de menor número com exatamente o
 * título do relatório (a busca do GitHub também acha issues que só citam o
 * título).
 */
export function findReportIssue(github) {
  const search = `repo:${REPO} is:issue in:title "${REPORT_TITLE}"`;
  const matches = github
    .graphql(FIND_QUERY, { search })
    .search.nodes.filter((node) => node.title === REPORT_TITLE);
  return matches.toSorted((a, b) => a.number - b.number)[0] ?? null;
}

/**
 * A milestone aberta de prazo mais próximo, isto é, a entrega em andamento;
 * sem nenhuma com prazo, a primeira aberta.
 */
export function nearestMilestone(milestones) {
  return milestones.find((milestone) => milestone.dueOn) ?? milestones[0];
}

function idOf(nodes, key, value) {
  return nodes.find((node) => node[key] === value)?.id;
}

/**
 * Traduz o que a issue precisa (responsável, labels, issue type e milestone)
 * nos IDs do `createIssue`, e devolve o que faltar no GitHub como problemas.
 */
export function resolveReportIssue(ids) {
  const { repository } = ids;
  const problems = [];
  const labelIds = REPORT_LABELS.map((name) => {
    const id = idOf(repository.labels.nodes, 'name', name);
    if (!id) problems.push(`a label ${name} não existe em ${REPO}`);
    return id;
  });
  const issueTypeId = idOf(
    repository.issueTypes.nodes,
    'name',
    REPORT_ISSUE_TYPE,
  );
  if (!issueTypeId)
    problems.push(`o issue type ${REPORT_ISSUE_TYPE} não existe`);
  const milestone = nearestMilestone(repository.milestones.nodes);
  if (!milestone) problems.push('não há milestone aberta');
  if (!ids.user?.id) problems.push(`o responsável ${OWNER} não foi encontrado`);
  return {
    problems,
    milestone: milestone?.title,
    input: {
      repositoryId: repository.id,
      title: REPORT_TITLE,
      assigneeIds: [ids.user?.id],
      labelIds,
      milestoneId: milestone?.id,
      issueTypeId,
    },
  };
}

function tryPin(github, issueId) {
  try {
    github.graphql(PIN_ISSUE, { input: { issueId } });
    return true;
  } catch {
    return false;
  }
}

function createReportIssue(github, body) {
  const resolved = resolveReportIssue(
    github.graphql(CREATION_QUERY, REPOSITORY),
  );
  if (resolved.problems.length > 0) {
    throw new Error(
      `a issue do relatório não foi criada: ${resolved.problems.join('; ')}`,
    );
  }
  const { issue } = github.graphql(CREATE_ISSUE, {
    input: { ...resolved.input, body },
  }).createIssue;
  return {
    url: issue.url,
    created: true,
    milestone: resolved.milestone,
    pinned: tryPin(github, issue.id),
  };
}

/**
 * Grava o relatório na issue fixada, criando-a completa (responsável, labels
 * `Docs` e `area:ci`, issue type `Task` e milestone) quando ainda não existe.
 */
export function publishReport(github, body) {
  const existing = findReportIssue(github);
  if (!existing) return createReportIssue(github, body);
  github.graphql(UPDATE_ISSUE, { input: { id: existing.id, body } });
  return { url: existing.url, created: false };
}
