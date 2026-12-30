#!/usr/bin/env node
import { defaultDeps, isMain, isPositiveInteger, parseCli } from './cli.mjs';
import {
  AREA_PREFIX,
  formatProblems,
  ISSUE_STATUS,
  issueRefs,
  issueTypeFor,
  missingSections,
  PRIORITIES,
  PROJECT,
  REPO,
  STATUSES,
  TYPE_LABELS,
} from './tracking.mjs';

const OPTIONS = {
  title: { type: 'string' },
  'body-file': { type: 'string' },
  type: { type: 'string' },
  area: { type: 'string', multiple: true },
  milestone: { type: 'string' },
  priority: { type: 'string' },
  estimate: { type: 'string' },
  status: { type: 'string', default: 'Todo' },
  parent: { type: 'string' },
  'blocked-by': { type: 'string', multiple: true },
  'dry-run': { type: 'boolean', default: false },
  help: { type: 'boolean', default: false },
};

// WHY: uma entrega por vez (rule `scope-confirmation`); a milestone de entrega
// começa com o número `NN` e um espaço, e a de tema não tem número.
const DELIVERY_MILESTONE = /^\d{2} /;

export const USAGE = String.raw`Uso: node tools/ai/github/issue-create.mjs \
  --title "<título>" --body-file <arquivo.md> --type <label de tipo> \
  --area <area:...> [--area <area:...>] --milestone "<NN Nome ou tema>" \
  --priority <${PRIORITIES.join('|')}> --estimate <número> \
  [--status "<${STATUSES.join('|')}>"] [--parent <n>] [--blocked-by <n> ...] [--dry-run]

Cria a issue em ${REPO} com tudo o que a rule github-tracking exige, numa
operação só: responsável (você), label de tipo, labels de área, issue type
(Feature, Bug ou Task, pela label de tipo), milestone, issue mãe e item no
Project ${PROJECT.number}; depois preenche o Status (na issue e no Project), Priority e Estimate e liga as
dependências ("bloqueada por"). Recusa, sem criar nada, quando falta campo,
quando a sub-issue não está na milestone da issue mãe e quando a milestone é de
entrega (\`NN Nome\`) e outra entrega ainda tem issue aberta.

O corpo precisa das seções "## Contexto", "## Escopo" e "## Critérios de aceite".
Labels de tipo: ${TYPE_LABELS.join(', ')}.
--dry-run confere tudo, inclusive no GitHub, e mostra o que seria criado.`;

function readBody(path, readFile) {
  if (!path) return { body: null, problems: [] };
  try {
    return { body: readFile(path), problems: [] };
  } catch (error) {
    return {
      body: '',
      problems: [`não foi possível ler --body-file: ${error.message}`],
    };
  }
}

function fieldProblems(values) {
  const problems = [];
  if (!values.title?.trim()) problems.push('falta --title');
  if (!TYPE_LABELS.includes(values.type)) {
    problems.push(`--type deve ser uma de: ${TYPE_LABELS.join(', ')}`);
  }
  if (!values.milestone?.trim()) {
    problems.push(
      'falta --milestone (a entrega em que o trabalho nasceu, `NN Nome`, ou, sem entrega em andamento, a milestone do tema)',
    );
  }
  if (!PRIORITIES.includes(values.priority)) {
    problems.push(`--priority deve ser uma de: ${PRIORITIES.join(', ')}`);
  }
  if (!/^\d+$/.test(values.estimate ?? '')) {
    problems.push(
      '--estimate deve ser um número inteiro, na escala do Project',
    );
  }
  if (!STATUSES.includes(values.status)) {
    problems.push(`--status deve ser um de: ${STATUSES.join(', ')}`);
  }
  return problems;
}

function areaProblems(areas) {
  if (areas.length === 0) {
    return ['falta ao menos um --area (`area:<área>`)'];
  }
  return areas
    .filter((area) => !area.startsWith(AREA_PREFIX))
    .map((area) => `--area ${area} não começa com \`${AREA_PREFIX}\``);
}

function relationProblems(values) {
  const problems = [];
  if (values.parent !== undefined && !isPositiveInteger(values.parent)) {
    problems.push('--parent deve ser o número de uma issue');
  }
  for (const blocker of values['blocked-by'] ?? []) {
    if (!isPositiveInteger(blocker)) {
      problems.push(`--blocked-by ${blocker} deve ser o número de uma issue`);
    }
  }
  return problems;
}

function bodyProblems(body) {
  if (body === null) {
    return ['falta --body-file (arquivo com o corpo da issue)'];
  }
  return missingSections(body).map(
    (section) => `o corpo não tem a seção \`## ${section}\``,
  );
}

export function validateIssue(values, body) {
  return [
    ...fieldProblems(values),
    ...areaProblems(values.area ?? []),
    ...relationProblems(values),
    ...bodyProblems(body),
  ];
}

function idOf(nodes, key, value) {
  return nodes.find((node) => node[key] === value)?.id;
}

function labelIds(labels, names, problems) {
  return names.map((name) => {
    const id = idOf(labels, 'name', name);
    if (!id) problems.push(`a label ${name} não existe em ${REPO}`);
    return id;
  });
}

function otherDeliveryProblems(milestones, title) {
  if (!DELIVERY_MILESTONE.test(title)) return [];
  return milestones
    .filter(
      (milestone) =>
        milestone.title !== title &&
        DELIVERY_MILESTONE.test(milestone.title) &&
        milestone.issues.totalCount > 0,
    )
    .map(
      ({ title: open }) =>
        `a entrega "${open}" ainda tem issue aberta, e é uma entrega por vez: use --milestone "${open}" (a parte do recurso é sub-issue da issue da entrega, com --parent) ou conclua essa entrega antes de abrir "${title}"`,
    );
}

function parentProblems(parent, values) {
  const inherited = parent.milestone?.title;
  if (inherited === values.milestone) return [];
  if (!inherited) {
    return [
      `a issue mãe #${values.parent} não tem milestone: ponha nela a milestone da entrega antes de criar a sub-issue`,
    ];
  }
  return [
    `a sub-issue fica na milestone da issue mãe: a #${values.parent} está em "${inherited}", e não em "${values.milestone}"; use --milestone "${inherited}" ou tire o --parent`,
  ];
}

/**
 * Traduz os nomes do pedido nos IDs que o `createIssue` do GraphQL espera.
 */
export function resolveCreation(ids, values) {
  const problems = [];
  const repository = ids.repository;
  const issueType = issueTypeFor(values.type);
  const issueTypeId = idOf(repository.issueTypes.nodes, 'name', issueType);
  if (!issueTypeId) problems.push(`o issue type ${issueType} não existe`);
  const milestoneId = idOf(
    repository.milestones.nodes,
    'title',
    values.milestone,
  );
  if (!milestoneId) {
    problems.push(
      `a milestone "${values.milestone}" não existe ou está fechada`,
    );
  }
  problems.push(
    ...otherDeliveryProblems(repository.milestones.nodes, values.milestone),
  );
  const projectId = ids.user?.projectV2?.id;
  if (!projectId)
    problems.push(`o Project ${PROJECT.number} não foi encontrado`);
  const labels = labelIds(
    repository.labels.nodes,
    [values.type, ...values.area],
    problems,
  );
  return {
    problems,
    projectId,
    input: {
      repositoryId: repository.id,
      title: values.title.trim(),
      assigneeIds: [ids.viewer.id],
      labelIds: labels,
      milestoneId,
      issueTypeId,
      projectV2Ids: [projectId],
    },
  };
}

function describePlan(values) {
  const blockers = values['blocked-by'] ?? [];
  const relations = [
    values.parent ? `mãe: #${values.parent}` : null,
    blockers.length > 0 ? `bloqueada por: ${issueRefs(blockers)}` : null,
  ].filter(Boolean);
  return [
    `- tipo: ${values.type} (issue type ${issueTypeFor(values.type)}); áreas: ${values.area.join(', ')}`,
    `- milestone: ${values.milestone}; responsável: você`,
    `- Project ${PROJECT.number}: Status ${values.status}, Priority ${values.priority}, Estimate ${values.estimate}`,
    ...(relations.length > 0 ? [`- ${relations.join('; ')}`] : []),
  ].join('\n');
}

function finishIssue(github, issue, plan) {
  const itemId =
    issue.projectItems.nodes.find((item) => item.project.id === plan.projectId)
      ?.id ?? github.addProjectItem(issue.id);
  github.setProjectFields(itemId, plan.fields);
  github.setIssueStatus(issue.id, ISSUE_STATUS[plan.fields.Status]);
  for (const blockingId of plan.blockingIds) {
    github.addBlockedBy(issue.id, blockingId);
  }
}

function linkParent(values, github, resolved) {
  if (!values.parent) return;
  const parent = github.readIssue(Number(values.parent));
  resolved.problems.push(...parentProblems(parent, values));
  resolved.input.parentIssueId = parent.id;
}

function prepare(values, deps) {
  const ids = deps.github.creationIds();
  const resolved = resolveCreation(ids, values);
  linkParent(values, deps.github, resolved);
  if (resolved.problems.length > 0) return resolved;
  resolved.blockingIds = (values['blocked-by'] ?? []).map((number) =>
    deps.github.issueNodeId(Number(number)),
  );
  resolved.fields = {
    Status: values.status,
    Priority: values.priority,
    Estimate: Number(values.estimate),
  };
  return resolved;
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
  const { body, problems: readProblems } = readBody(
    values['body-file'],
    deps.readFile,
  );
  const problems = [...readProblems, ...validateIssue(values, body)];
  if (problems.length > 0) {
    deps.error(formatProblems('A issue não foi criada:', problems));
    return 2;
  }

  let plan;
  try {
    plan = prepare(values, deps);
  } catch (error) {
    deps.error(`A issue não foi criada: ${error.message}`);
    return 1;
  }
  if (plan.problems.length > 0) {
    deps.error(formatProblems('A issue não foi criada:', plan.problems));
    return 2;
  }
  if (values['dry-run']) {
    deps.log(
      `Tudo certo para criar "${values.title.trim()}":\n${describePlan(values)}`,
    );
    return 0;
  }

  let issue;
  try {
    issue = deps.github.createIssue({ ...plan.input, body });
  } catch (error) {
    deps.error(`A issue não foi criada: ${error.message}`);
    return 1;
  }
  try {
    finishIssue(deps.github, issue, plan);
  } catch (error) {
    deps.error(
      `A issue #${issue.number} foi criada (${issue.url}), mas faltou terminar: ${error.message}. Complete pelo Project e pela própria issue.`,
    );
    return 1;
  }
  deps.log(
    `Issue #${issue.number} criada: ${issue.url}\n${describePlan(values)}`,
  );
  return 0;
}

if (isMain(import.meta.url)) process.exitCode = main(process.argv.slice(2));
