/**
 * Regras do registro de trabalho nas Issues, nos PRs e no Project do GitHub
 * (rule `github-tracking`), compartilhadas pelos scripts de criação, pelos
 * checks dos workflows e pelo hook do Claude Code.
 */

export const REPO = 'mateusmacedo/process-platform';
export const PROJECT = { owner: 'mateusmacedo', number: 6 };

export const TYPE_LABELS = [
  'Feature',
  'Bug',
  'Improvement',
  'Refactor',
  'Tests',
  'CI',
  'Tooling',
  'Docs',
  'Chore',
  'Spike',
];
export const AREA_PREFIX = 'area:';
export const SURVEY_LABEL = 'survey';
export const PRIORITIES = ['P0', 'P1', 'P2'];
export const STATUSES = ['Todo', 'In Progress', 'Done'];

// WHY: a issue tem um Status próprio, separado do campo Status do Project, e
// nenhuma automação do GitHub copia um para o outro fora do fechamento.
export const ISSUE_STATUS = {
  Todo: 'Todo',
  'In Progress': 'In progress',
  Done: 'Done',
};
export const ISSUE_SECTIONS = ['Contexto', 'Escopo', 'Critérios de aceite'];
export const BRANCH_TYPES = [
  'feat',
  'fix',
  'refactor',
  'perf',
  'docs',
  'test',
  'chore',
];

const BRANCH_TYPE_LABELS = new Map([
  ['feat', 'Feature'],
  ['fix', 'Bug'],
  ['refactor', 'Refactor'],
  ['perf', 'Improvement'],
  ['docs', 'Docs'],
  ['test', 'Tests'],
  ['chore', 'Chore'],
]);

const PR_TITLE =
  /^(?<prefix>[a-z]+(?:\([^)]+\))?!?): \[GH-(?<issue>\d+)\] (?<subject>.+)$/;
const CLOSES = /\bCloses #(\d+)\b/g;

export function issueTypeFor(typeLabel) {
  if (typeLabel === 'Feature' || typeLabel === 'Bug') return typeLabel;
  return 'Task';
}

export function typeLabelsOf(labels) {
  return labels.filter((label) => TYPE_LABELS.includes(label));
}

export function areaLabelsOf(labels) {
  return labels.filter((label) => label.startsWith(AREA_PREFIX));
}

export function typeLabelForBranch(branch = '') {
  const slash = branch.indexOf('/');
  if (slash <= 0) return null;
  return BRANCH_TYPE_LABELS.get(branch.slice(0, slash)) ?? null;
}

export function issueRefs(numbers) {
  return numbers.map((number) => `#${number}`).join(', ');
}

export function missingSections(body) {
  return ISSUE_SECTIONS.filter(
    (section) => !new RegExp(`^#{2,3} +${section} *$`, 'm').test(body ?? ''),
  );
}

export function parsePrTitle(title) {
  const groups = PR_TITLE.exec(title ?? '')?.groups;
  if (!groups) return null;
  return {
    issue: Number(groups.issue),
    commitHeader: `${groups.prefix}: ${groups.subject}`,
  };
}

export function closedIssues(body) {
  return [...(body ?? '').matchAll(CLOSES)].map((match) => Number(match[1]));
}

export function branchProblem(branch, issue) {
  const pattern = new RegExp(
    `^(${BRANCH_TYPES.join('|')})/GH-${issue}-[a-z0-9]+(-[a-z0-9]+)*$`,
  );
  if (pattern.test(branch ?? '')) return null;
  return `a branch "${branch}" não segue \`tipo/GH-${issue}-descricao-curta\` (tipos: ${BRANCH_TYPES.join(', ')})`;
}

function typeLabelProblems(labels) {
  const types = typeLabelsOf(labels);
  if (types.length === 0) {
    return [`falta a label de tipo (uma de: ${TYPE_LABELS.join(', ')})`];
  }
  if (types.length > 1) {
    return [`há mais de uma label de tipo (${types.join(', ')}); deixe só uma`];
  }
  return [];
}

function trackingProblems({ labels, milestone, assignees }) {
  const problems = typeLabelProblems(labels);
  if (areaLabelsOf(labels).length === 0) {
    problems.push('falta ao menos uma label de área (`area:<área>`)');
  }
  if (!milestone) problems.push('falta a milestone da entrega');
  if (assignees.length === 0) problems.push('falta o responsável (assignee)');
  return problems;
}

function issueTypeProblems(labels, issueType) {
  const types = typeLabelsOf(labels);
  if (types.length !== 1) return [];
  const expected = issueTypeFor(types[0]);
  if (!issueType)
    return [`falta o issue type (\`${expected}\`, pela label \`${types[0]}\`)`];
  if (issueType !== expected) {
    return [
      `o issue type é \`${issueType}\`, mas a label \`${types[0]}\` pede \`${expected}\``,
    ];
  }
  return [];
}

/**
 * @param {{labels: string[], issueType: string | null, milestone: string | null, assignees: string[]}} issue
 * @returns {string[]} o que falta, em PT-BR; vazio quando a issue está completa
 */
export function checkIssue(issue) {
  return [
    ...trackingProblems(issue),
    ...issueTypeProblems(issue.labels, issue.issueType),
  ];
}

function titleProblems(title, lintTitle) {
  const parsed = parsePrTitle(title);
  if (!parsed) {
    return [
      `o título não segue \`tipo(scope): [GH-<n>] descrição\`: "${title}"`,
    ];
  }
  return lintTitle(parsed.commitHeader).map(
    (error) => `o título não passa no commitlint: ${error}`,
  );
}

function closesProblems(title, body) {
  const issue = parsePrTitle(title)?.issue;
  const closed = closedIssues(body);
  if (closed.length === 0) return ['o corpo não tem `Closes #<n>`'];
  if (issue !== undefined && !closed.includes(issue)) {
    return [
      `o corpo fecha ${issueRefs(closed)}, mas o título é da GH-${issue}`,
    ];
  }
  return [];
}

/**
 * @param {{title: string, body: string, labels: string[], milestone: string | null, assignees: string[]}} pr
 * @param {(header: string) => string[]} lintTitle erros do commitlint para o
 *   cabeçalho do título sem a chave `[GH-<n>]`
 * @returns {string[]} o que falta, em PT-BR; vazio quando o PR está completo
 */
export function checkPullRequest(pr, lintTitle) {
  return [
    ...titleProblems(pr.title, lintTitle),
    ...closesProblems(pr.title, pr.body),
    ...trackingProblems(pr),
  ];
}

export function formatProblems(header, problems) {
  return [header, '', ...problems.map((problem) => `- ${problem}`)].join('\n');
}
