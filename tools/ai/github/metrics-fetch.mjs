import { parseSurvey } from './metrics-survey.mjs';
import { earliest, isoDay, toTime } from './metrics-time.mjs';
import { REPO, SURVEY_LABEL } from './tracking.mjs';

const [OWNER, NAME] = REPO.split('/');
const REPOSITORY = { owner: OWNER, name: NAME };
const MAIN_BRANCH = 'main';
const MAIN_REF = `refs/heads/${MAIN_BRANCH}`;
const MAX_PAGES = 50;
const BOT_TYPE = 'Bot';
const SONAR_API = 'https://sonarcloud.io/api';
const SONAR_MEASURES = [
  'coverage',
  'bugs',
  'vulnerabilities',
  'code_smells',
  'duplicated_lines_density',
  'security_hotspots',
  'ncloc',
];
const HTTP_TIMEOUT_MS = 15_000;
const HISTORY_PAGE_SIZE = '1000';

export const CI_WORKFLOW = 'CI';

const CHECK_SUITES = `checkSuites(first:30){nodes{conclusion workflowRun{event createdAt updatedAt workflow{name}}}}`;

/**
 * Campos de PR que o relatório e o script do Project leem; os do script vêm de
 * `closedByPullRequestsReferences` e só usam o começo da lista.
 */
export const PULL_REQUEST_FIELDS = `number title headRefName isDraft createdAt updatedAt mergedAt closedAt
  labels(first:20){nodes{name}}
  commits(first:100){nodes{commit{authoredDate}}}
  reviews(first:20){nodes{submittedAt author{login __typename}}}
  mergeCommit{oid}
  closingIssuesReferences(first:10){nodes{number}}
  lastCommit:commits(last:1){nodes{commit{${CHECK_SUITES}}}}`;

const PULL_REQUESTS_QUERY = `query($owner:String!,$name:String!,$base:String!,$states:[PullRequestState!],$cursor:String){
  repository(owner:$owner,name:$name){
    pullRequests(first:50,after:$cursor,baseRefName:$base,states:$states,orderBy:{field:UPDATED_AT,direction:DESC}){
      pageInfo{hasNextPage endCursor}
      nodes{${PULL_REQUEST_FIELDS}}
    }
  }
}`;

const ISSUES_QUERY = `query($owner:String!,$name:String!,$cursor:String){
  repository(owner:$owner,name:$name){
    issues(first:100,after:$cursor,orderBy:{field:UPDATED_AT,direction:DESC}){
      pageInfo{hasNextPage endCursor}
      nodes{number createdAt updatedAt closedAt issueType{name} labels(first:20){nodes{name}}}
    }
  }
}`;

const MAIN_HISTORY_QUERY = `query($owner:String!,$name:String!,$ref:String!,$since:GitTimestamp!,$cursor:String){
  repository(owner:$owner,name:$name){
    ref(qualifiedName:$ref){
      target{... on Commit{
        history(first:100,since:$since,after:$cursor){
          pageInfo{hasNextPage endCursor}
          nodes{oid ${CHECK_SUITES}}
        }
      }}
    }
  }
}`;

const RELEASES_QUERY = `query($owner:String!,$name:String!){
  repository(owner:$owner,name:$name){
    releases(first:100,orderBy:{field:CREATED_AT,direction:DESC}){nodes{tagName publishedAt isDraft}}
  }
}`;

const SURVEY_QUERY = `query($search:String!){
  search(query:$search,type:ISSUE,first:100){nodes{... on Issue{createdAt body}}}
}`;

function collectPages(github, query, variables, connection, stopWhen) {
  const nodes = [];
  let cursor = null;
  for (let page = 0; page < MAX_PAGES; page += 1) {
    const result = connection(github.graphql(query, { ...variables, cursor }));
    nodes.push(...result.nodes);
    if (!result.pageInfo.hasNextPage || result.nodes.some(stopWhen)) {
      return nodes;
    }
    cursor = result.pageInfo.endCursor;
  }
  throw new Error(
    `mais de ${MAX_PAGES} páginas de resultados do GitHub; reduza a janela`,
  );
}

const noStop = () => false;
const labelNames = (node) => (node.labels?.nodes ?? []).map((l) => l.name);

function ciRunsOf(suites, commit = null) {
  return suites
    .filter((suite) => suite.workflowRun?.workflow?.name === CI_WORKFLOW)
    .map((suite) => ({
      commit,
      createdAt: suite.workflowRun.createdAt,
      updatedAt: suite.workflowRun.updatedAt,
      conclusion: suite.conclusion,
      event: suite.workflowRun.event,
    }));
}

/**
 * Normaliza um PR do GraphQL; aceita o PR de `pullRequests` e o de
 * `closedByPullRequestsReferences`, que traz menos campos.
 */
export function normalizePullRequest(node) {
  const lastSuites =
    node.lastCommit?.nodes?.[0]?.commit?.checkSuites?.nodes ?? [];
  return {
    number: node.number,
    title: node.title ?? '',
    branch: node.headRefName ?? '',
    draft: Boolean(node.isDraft),
    createdAt: node.createdAt,
    mergedAt: node.mergedAt ?? null,
    closedAt: node.closedAt ?? null,
    labels: labelNames(node),
    firstCommitAt: earliest(
      (node.commits?.nodes ?? []).map((entry) => entry.commit.authoredDate),
    ),
    firstReviewAt: earliest(
      (node.reviews?.nodes ?? [])
        .filter(
          (review) =>
            review.submittedAt && review.author?.__typename !== BOT_TYPE,
        )
        .map((review) => review.submittedAt),
    ),
    mergeCommit: node.mergeCommit?.oid ?? null,
    closes: (node.closingIssuesReferences?.nodes ?? []).map((n) => n.number),
    ciRuns: ciRunsOf(lastSuites),
  };
}

function pullRequestPages(github, states, since) {
  const stopWhen = since
    ? (node) => toTime(node.updatedAt) < toTime(since)
    : noStop;
  return collectPages(
    github,
    PULL_REQUESTS_QUERY,
    { ...REPOSITORY, base: MAIN_BRANCH, states },
    (data) => data.repository.pullRequests,
    stopWhen,
  );
}

/**
 * PRs para a `main` com atividade na janela, mais todos os que seguem abertos,
 * porque o WIP conta PR aberto há mais tempo que a janela.
 */
export function fetchPullRequests(github, since) {
  const byNumber = new Map();
  const open = pullRequestPages(github, ['OPEN']);
  const recent = pullRequestPages(github, ['OPEN', 'MERGED', 'CLOSED'], since);
  for (const node of [...open, ...recent]) {
    if (open.includes(node) || toTime(node.updatedAt) >= toTime(since)) {
      byNumber.set(node.number, node);
    }
  }
  return [...byNumber.values()].map(normalizePullRequest);
}

/**
 * Issues de trabalho com atividade na janela; a resposta da pesquisa de
 * experiência (label `survey`) não é trabalho e fica de fora de toda conta.
 */
export function fetchIssues(github, since) {
  return collectPages(
    github,
    ISSUES_QUERY,
    REPOSITORY,
    (data) => data.repository.issues,
    (node) => toTime(node.updatedAt) < toTime(since),
  )
    .filter((node) => toTime(node.updatedAt) >= toTime(since))
    .filter((node) => !labelNames(node).includes(SURVEY_LABEL))
    .map((node) => ({
      number: node.number,
      createdAt: node.createdAt,
      closedAt: node.closedAt ?? null,
      labels: labelNames(node),
      type: node.issueType?.name ?? null,
    }));
}

const EMPTY_HISTORY = { nodes: [], pageInfo: { hasNextPage: false } };

/**
 * Runs do CI nos commits da `main` desde o começo da janela (o `push` que o
 * merge dispara).
 */
export function fetchMainRuns(github, since) {
  const commits = collectPages(
    github,
    MAIN_HISTORY_QUERY,
    { ...REPOSITORY, ref: MAIN_REF, since: since.toISOString() },
    (data) => data.repository.ref?.target.history ?? EMPTY_HISTORY,
    noStop,
  );
  return commits.flatMap((commit) =>
    ciRunsOf(commit.checkSuites.nodes, commit.oid),
  );
}

export function fetchReleases(github) {
  return github
    .graphql(RELEASES_QUERY, REPOSITORY)
    .repository.releases.nodes.filter(
      (release) => !release.isDraft && release.publishedAt,
    )
    .map((release) => ({
      tag: release.tagName,
      publishedAt: release.publishedAt,
    }));
}

export function fetchSurvey(github, since) {
  const search = `repo:${REPO} is:issue label:${SURVEY_LABEL} created:>=${isoDay(since)}`;
  return github
    .graphql(SURVEY_QUERY, { search })
    .search.nodes.map((node) => ({
      createdAt: node.createdAt,
      parsed: parseSurvey(node.body),
    }))
    .filter((entry) => entry.parsed)
    .map((entry) => ({ createdAt: entry.createdAt, ...entry.parsed }));
}

export function sonarProjectKey(properties) {
  const match = /^sonar\.projectKey=(.+)$/m.exec(properties);
  if (!match)
    throw new Error('sonar.projectKey não está no sonar-project.properties');
  return match[1].trim();
}

function sonarUrl(endpoint, params) {
  const url = new URL(`${SONAR_API}/${endpoint}`);
  for (const [name, value] of Object.entries(params)) {
    url.searchParams.set(name, value);
  }
  return url.toString();
}

export async function httpGetJson(url) {
  const response = await fetch(url, {
    headers: { Accept: 'application/json' },
    signal: AbortSignal.timeout(HTTP_TIMEOUT_MS),
  });
  if (!response.ok) {
    throw new Error(`${new URL(url).host} respondeu ${response.status}`);
  }
  return response.json();
}

function sonarMeasures(component) {
  return Object.fromEntries(
    component.measures
      .filter((measure) => measure.value !== undefined)
      .map((measure) => [measure.metric, Number(measure.value)]),
  );
}

/**
 * Quality gate, medidas e histórico de cobertura da `main` na API pública do
 * SonarCloud (sem token); uma falha vira `{ error }`, para o relatório sair
 * mesmo sem o SonarCloud.
 */
export async function fetchSonar(fetchJson, projectKey, since) {
  try {
    const gate = await fetchJson(
      sonarUrl('qualitygates/project_status', { projectKey }),
    );
    const current = await fetchJson(
      sonarUrl('measures/component', {
        component: projectKey,
        metricKeys: SONAR_MEASURES.join(','),
      }),
    );
    const history = await fetchJson(
      sonarUrl('measures/search_history', {
        component: projectKey,
        metrics: 'coverage',
        from: isoDay(since),
        ps: HISTORY_PAGE_SIZE,
      }),
    );
    const coverage = history.measures.find((m) => m.metric === 'coverage');
    return {
      gate: gate.projectStatus.status,
      failedConditions: gate.projectStatus.conditions
        .filter((condition) => condition.status !== 'OK')
        .map((condition) => condition.metricKey),
      measures: sonarMeasures(current.component),
      coverageHistory: (coverage?.history ?? [])
        .filter((point) => point.value !== undefined)
        .map((point) => ({ at: point.date, value: Number(point.value) })),
    };
  } catch (error) {
    return { error: error.message };
  }
}

export async function collectMetricsData({
  github,
  fetchJson,
  now,
  weeks,
  sonarKey,
}) {
  const since = weeks[0].start;
  const pullRequests = fetchPullRequests(github, since);
  const mainRuns = fetchMainRuns(github, since);
  return {
    now,
    weeks,
    pullRequests,
    issues: fetchIssues(github, since),
    releases: fetchReleases(github),
    mainRuns,
    ciRuns: [...pullRequests.flatMap((pr) => pr.ciRuns), ...mainRuns],
    survey: fetchSurvey(github, since),
    sonar: await fetchSonar(fetchJson, sonarKey, since),
  };
}
