import { FOLLOW_UP_HOURS } from './metrics-calculate.mjs';
import {
  bulletList,
  EMPTY_CELL,
  format,
  sourceAndFormula,
  table,
  xyChart,
} from './metrics-markdown.mjs';
import { isoDay, weekLabel } from './metrics-time.mjs';

export const REPORT_TITLE = 'Métricas de engenharia';
export const REPORT_MAX_LENGTH = 60_000;

const GUIDE = 'docs/guides/github.md';
const FOLLOW_UP_DAYS = FOLLOW_UP_HOURS / 24;
const PERCENT_CEILING = 100;
const SURVEY_QUESTIONS = {
  satisfaction: 'Satisfação (1 = muito insatisfeito, 5 = muito satisfeito)',
  cognitiveLoad:
    'Carga cognitiva (1 = muito baixa, 5 = muito alta; menor é melhor)',
  flow: 'Fluxo (1 = quase nunca, 5 = sempre)',
};

function withUnit(value, unit) {
  const text = format(value);
  return text === EMPTY_CELL ? text : `${text} ${unit}`;
}

function inParentheses(text) {
  return text ? ` (${text})` : '';
}

function weeklyChart(metrics, { title, yTitle, series, ceiling }) {
  return xyChart({
    title,
    yTitle,
    labels: metrics.weeks.map(weekLabel),
    series,
    ceiling,
  });
}

function overview(metrics) {
  const { weeks, delivery, leadTime, failures, restoration, ci, review } =
    metrics;
  const { flow, quality } = metrics;
  const bugs = restoration.bugs.summary;
  const main = restoration.main.summary;
  const gate = quality?.error ? 'indisponível' : (quality?.gate ?? EMPTY_CELL);
  const coverage = quality?.measures?.coverage;
  const rows = [
    ['Merges na `main`', String(delivery.totalMerges)],
    ['Releases', String(delivery.totalReleases)],
    ['Lead time de mudança (mediana)', withUnit(leadTime.overall.median, 'h')],
    [
      'Taxa de falha de mudança',
      `${withUnit(failures.overall, '%')} (${failures.failed} de ${failures.total})`,
    ],
    ['Restauração, issues `Bug` (mediana)', withUnit(bugs.median, 'h')],
    ['Restauração, `main` vermelha (mediana)', withUnit(main.median, 'h')],
    ['Duração do CI (mediana)', withUnit(ci.overall.median, 'min')],
    [
      'Tempo até a primeira revisão (mediana)',
      withUnit(review.overall.median, 'h'),
    ],
    ['Cycle time de issue (mediana)', withUnit(flow.cycleOverall.median, 'h')],
    ['PRs abertos agora (WIP)', String(flow.wipWeekly.at(-1) ?? 0)],
    ['Quality gate do SonarCloud', gate],
    ['Cobertura do SonarCloud', withUnit(coverage, '%')],
  ];
  return [
    `Janela de ${weeks.length} semanas, de ${isoDay(weeks[0].start)} a ${isoDay(weeks.at(-1).end.getTime() - 1)}.`,
    table(['Indicador', 'Na janela'], rows),
  ].join('\n\n');
}

function header(now) {
  return [
    `# ${REPORT_TITLE}`,
    [
      `Atualizado em ${now.toISOString()} pelo workflow \`Engineering metrics\`; cada execução substitui este texto.`,
      'A semana vai de segunda a domingo, em UTC, e a última é parcial.',
      'O repositório não tem deploy na AWS: **entrega = merge na `main`** (e release, quando houver).',
      `Como ler, o que cada sigla mede e os gráficos dos Insights do Project: \`${GUIDE}\`, seção "Métricas de engenharia".`,
    ].join('\n'),
    '> Semana sem ocorrência aparece como `-` nas tabelas e como 0 nos gráficos. Se um gráfico não renderizar, a tabela "Dados por semana" traz os mesmos números.',
  ].join('\n\n');
}

function deliverySection(metrics) {
  const { delivery } = metrics;
  return [
    '### Frequência de entrega',
    sourceAndFormula(
      'PRs mesclados na `main` (GraphQL, `pullRequests`, campo `mergedAt`) e releases publicadas (`releases`, campo `publishedAt`, sem rascunho).',
      'contagem por semana, pela data do merge ou da publicação.',
    ),
    weeklyChart(metrics, {
      title: 'Entregas por semana',
      yTitle: 'Merges (barras) e releases (linha)',
      series: [
        { kind: 'bar', values: delivery.merges },
        { kind: 'line', values: delivery.releases },
      ],
    }),
    `Na janela: ${delivery.totalMerges} merges e ${delivery.totalReleases} releases.`,
  ].join('\n\n');
}

function leadTimeSection(metrics) {
  const { overall } = metrics.leadTime;
  return [
    '### Lead time de mudança',
    sourceAndFormula(
      'PRs mesclados na `main`: primeiro commit é o menor `authoredDate` entre os commits do PR (até 100, o limite do merge por rebase do GitHub) e o merge é `mergedAt`.',
      '`mergedAt` menos o primeiro commit, em horas; mediana por semana do merge.',
    ),
    weeklyChart(metrics, {
      title: 'Lead time de mudança (mediana)',
      yTitle: 'Horas',
      series: [{ kind: 'bar', values: metrics.leadTime.weekly }],
    }),
    `Na janela: mediana ${withUnit(overall.median, 'h')}, p90 ${withUnit(overall.p90, 'h')}, média ${withUnit(overall.average, 'h')}, em ${overall.count} PRs.`,
  ].join('\n\n');
}

function failureSection(metrics) {
  const { failures } = metrics;
  const numbers = failures.failedNumbers.map((n) => `#${n}`).join(', ');
  const failedMerges = inParentheses(numbers);
  return [
    '### Taxa de falha de mudança',
    sourceAndFormula(
      'PRs mesclados na `main` e o run do workflow `CI` no commit do merge (check suite, GraphQL).',
      `merges com falha divididos pelos merges, em %. O merge conta como falha quando o \`CI\` do commit dele na \`main\` termina em falha, ou quando o merge seguinte, em até ${FOLLOW_UP_DAYS} dias, é uma correção (label \`Bug\`, ou branch ou título começando por \`fix\` ou \`revert\`) com ao menos uma \`area:*\` em comum com ele, sem contar \`area:docs\`; o PR só de documentação (label \`Docs\`) não conta por esse caminho. Cada merge conta uma vez.`,
    ),
    weeklyChart(metrics, {
      title: 'Taxa de falha de mudança',
      yTitle: 'Percentual dos merges',
      series: [{ kind: 'bar', values: failures.weekly }],
      ceiling: PERCENT_CEILING,
    }),
    `Na janela: ${withUnit(failures.overall, '%')}, ${failures.failed} de ${failures.total} merges${failedMerges}.`,
  ].join('\n\n');
}

function restorationRow(label, group, open) {
  return [
    label,
    String(group.summary.count),
    format(group.summary.median),
    format(group.summary.p90),
    open,
  ];
}

function restorationSection(metrics) {
  const { bugs, main } = metrics.restoration;
  const openBugs = bugs.open.map((n) => `#${n}`).join(', ') || '0';
  const openMain = main.open
    ? `desde ${isoDay(main.open.from)} (${format(main.open.hours)} h)`
    : '0';
  return [
    '### Tempo de restauração',
    sourceAndFormula(
      'issues `Bug` (`createdAt`, `closedAt`, label `Bug` ou issue type `Bug`) e os runs do workflow `CI` nos commits da `main` (`updatedAt`).',
      '`Bug`: `closedAt` menos `createdAt`, das issues fechadas na janela. `main` vermelha: do fim do primeiro run com falha até o fim do primeiro run seguinte com sucesso; o episódio ainda vermelho conta como aberto.',
    ),
    table(
      ['Origem', 'Resolvidos', 'Mediana (h)', 'p90 (h)', 'Em aberto'],
      [
        restorationRow('Issues `Bug`', bugs, openBugs),
        restorationRow('`main` vermelha', main, openMain),
      ],
    ),
  ].join('\n\n');
}

function ciSection(metrics) {
  const { overall, failed } = metrics.ci;
  return [
    '### Duração do CI',
    sourceAndFormula(
      'runs do workflow `CI`: o último run de cada PR para a `main` e os runs do `push` na `main` (check suites, GraphQL; `createdAt` e `updatedAt` do run).',
      '`updatedAt` menos `createdAt` do run, em minutos (inclui a espera na fila), só de runs que terminaram com sucesso ou falha; mediana por semana de início.',
    ),
    weeklyChart(metrics, {
      title: 'Duração do CI (mediana)',
      yTitle: 'Minutos',
      series: [{ kind: 'bar', values: metrics.ci.weekly }],
    }),
    `Na janela: mediana ${withUnit(overall.median, 'min')}, p90 ${withUnit(overall.p90, 'min')}, em ${overall.count} runs (${failed} com falha).`,
  ].join('\n\n');
}

function reviewSection(metrics) {
  const { overall, reviewed, withoutReview, total } = metrics.review;
  return [
    '### Tempo até a primeira revisão',
    sourceAndFormula(
      'PRs para a `main` criados na janela e seus `reviews` (`submittedAt`), sem contas de bot.',
      'primeira revisão menos a criação do PR, em horas; mediana por semana de criação. PR sem revisão fica fora da mediana e é contado à parte.',
    ),
    weeklyChart(metrics, {
      title: 'Tempo até a primeira revisão (mediana)',
      yTitle: 'Horas',
      series: [{ kind: 'bar', values: metrics.review.weekly }],
    }),
    `Na janela: mediana ${withUnit(overall.median, 'h')}; ${reviewed} de ${total} PRs tiveram revisão e ${withoutReview} não tiveram.`,
  ].join('\n\n');
}

function surveySection(metrics) {
  const { count, averages, comments } = metrics.survey;
  const body =
    count === 0
      ? 'Nenhuma resposta na janela. Para responder, abra uma issue pelo formulário "Pesquisa de experiência" (`.github/ISSUE_TEMPLATE`).'
      : [
          table(
            ['Pergunta', 'Média'],
            Object.entries(SURVEY_QUESTIONS).map(([key, label]) => [
              label,
              format(averages[key]),
            ]),
          ),
          `Respostas na janela: ${count}.`,
          comments.length > 0
            ? `Comentários mais recentes:\n\n${bulletList(comments)}`
            : 'Nenhum comentário na janela.',
        ].join('\n\n');
  return [
    '### Pesquisa de percepção',
    sourceAndFormula(
      'issues com a label `survey` (as respostas do formulário "Pesquisa de experiência") abertas na janela, buscadas por label; as notas saem do corpo da issue.',
      'média das notas de 1 a 5 de cada pergunta; comentários resumidos em uma linha, sem marcação.',
    ),
    body,
  ].join('\n\n');
}

function activitySection(metrics) {
  const { activity } = metrics;
  return [
    '### Atividade',
    sourceAndFormula(
      'PRs para a `main` (`createdAt`, `mergedAt`) e issues (`createdAt`, `closedAt`).',
      'contagem por semana de cada evento.',
    ),
    weeklyChart(metrics, {
      title: 'PRs e issues abertos por semana',
      yTitle: 'PRs abertos (barras) e issues abertas (linha)',
      series: [
        { kind: 'bar', values: activity.pullRequestsOpened },
        { kind: 'line', values: activity.issuesOpened },
      ],
    }),
  ].join('\n\n');
}

function flowSection(metrics) {
  const { flow } = metrics;
  return [
    '### Eficiência e fluxo',
    sourceAndFormula(
      'issues fechadas na janela, o PR que as fechou (`closingIssuesReferences`, primeiro commit por `authoredDate`) e PRs para a `main` (`createdAt`, `mergedAt`, `closedAt`).',
      'cycle time = `closedAt` da issue menos o primeiro commit do PR que a fechou (ou menos a criação da issue, se ela veio depois), em horas, mediana por semana do fechamento. Lead time do pedido = `closedAt` menos `createdAt` da issue. WIP = PRs abertos no fim da semana (na semana atual, agora).',
    ),
    weeklyChart(metrics, {
      title: 'Cycle time de issue (mediana)',
      yTitle: 'Horas',
      series: [{ kind: 'bar', values: flow.cycleWeekly }],
    }),
    weeklyChart(metrics, {
      title: 'WIP: PRs abertos no fim da semana',
      yTitle: 'PRs',
      series: [{ kind: 'bar', values: flow.wipWeekly }],
    }),
    `Na janela: cycle time mediano ${withUnit(flow.cycleOverall.median, 'h')} (${flow.cycleOverall.count} issues) e lead time do pedido mediano ${withUnit(flow.leadOverall.median, 'h')} (${flow.leadOverall.count} issues).`,
  ].join('\n\n');
}

function qualityRows(measures) {
  return [
    ['Cobertura', withUnit(measures.coverage, '%')],
    ['Bugs', format(measures.bugs, 0)],
    ['Vulnerabilidades', format(measures.vulnerabilities, 0)],
    ['Code smells', format(measures.code_smells, 0)],
    ['Hotspots de segurança', format(measures.security_hotspots, 0)],
    ['Duplicação', withUnit(measures.duplicated_lines_density, '%')],
    ['Linhas de código', format(measures.ncloc, 0)],
  ];
}

function qualityBody(metrics) {
  const { quality, failures } = metrics;
  if (!quality || quality.error) {
    return `SonarCloud indisponível nesta execução (${quality?.error ?? 'sem consulta'}); o gate e a cobertura voltam na próxima.`;
  }
  const failed = quality.failedConditions.join(', ');
  const failedConditions = inParentheses(
    failed && `condições em falha: ${failed}`,
  );
  return [
    `Taxa de falha de mudança na janela: ${withUnit(failures.overall, '%')} (veja DORA).`,
    `Quality gate: **${quality.gate}**${failedConditions}.`,
    table(['Medida na `main`', 'Valor'], qualityRows(quality.measures)),
    weeklyChart(metrics, {
      title: 'Cobertura do SonarCloud',
      yTitle: 'Percentual',
      series: [{ kind: 'line', values: quality.coverageWeekly }],
      ceiling: PERCENT_CEILING,
    }),
  ].join('\n\n');
}

function performanceSection(metrics) {
  return [
    '### Desempenho',
    sourceAndFormula(
      'a taxa de falha de mudança (DORA) e a API pública do SonarCloud, sem token: `qualitygates/project_status`, `measures/component` e `measures/search_history`, da branch `main`.',
      'cobertura da semana = último valor registrado até o fim dela (semana sem registro anterior fica em 0 no gráfico).',
    ),
    qualityBody(metrics),
  ].join('\n\n');
}

function dataByWeek(metrics) {
  const { weeks, delivery, leadTime, failures, ci, review, flow, activity } =
    metrics;
  const coverage = metrics.quality?.coverageWeekly ?? [];
  const rows = weeks.map((week, index) => [
    weekLabel(week),
    String(delivery.merges[index]),
    String(delivery.releases[index]),
    String(activity.pullRequestsOpened[index]),
    String(activity.issuesOpened[index]),
    String(activity.issuesClosed[index]),
    format(leadTime.weekly[index]),
    format(failures.weekly[index]),
    format(ci.weekly[index]),
    format(review.weekly[index]),
    format(flow.cycleWeekly[index]),
    String(flow.wipWeekly[index]),
    format(coverage[index]),
  ]);
  return [
    '## Dados por semana',
    table(
      [
        'Semana',
        'Merges',
        'Releases',
        'PRs abertos',
        'Issues abertas',
        'Issues fechadas',
        'Lead time (h)',
        'Falha (%)',
        'CI (min)',
        '1ª revisão (h)',
        'Cycle time (h)',
        'WIP',
        'Cobertura (%)',
      ],
      rows,
    ),
  ].join('\n\n');
}

function limitations() {
  return [
    '## Limites',
    bulletList([
      'O `GITHUB_TOKEN` do workflow não acessa o Project de usuário: `Status`, `Priority` e `Estimate` não entram aqui. Os campos numéricos do Project vêm do script local (guia do GitHub).',
      'Issue com a label `survey` (resposta da pesquisa) não é trabalho: fica fora de atividade, lead time, cycle time e restauração.',
      'Sem deploy na AWS, a entrega é o merge na `main` e a release; a taxa de falha usa o CI da `main` e as correções que seguem o merge, e não incidentes de produção.',
      'Os gráficos usam `xychart-beta` do Mermaid. O GitHub não publica a versão do Mermaid que usa; um bloco `mermaid` com a palavra `info` no corpo mostra qual está em uso, e a tabela "Dados por semana" cobre o caso de o gráfico não renderizar.',
    ]),
  ].join('\n\n');
}

/**
 * Monta o relatório em Markdown com gráficos Mermaid.
 */
export function renderReport(metrics, now) {
  const text = [
    header(now),
    '## Resumo',
    overview(metrics),
    '## DORA',
    deliverySection(metrics),
    leadTimeSection(metrics),
    failureSection(metrics),
    restorationSection(metrics),
    '## DevEx',
    ciSection(metrics),
    reviewSection(metrics),
    surveySection(metrics),
    '## SPACE',
    activitySection(metrics),
    flowSection(metrics),
    performanceSection(metrics),
    dataByWeek(metrics),
    limitations(),
  ].join('\n\n');
  return `${text}\n`;
}
