import { summarizeSurvey } from './metrics-survey.mjs';
import {
  hoursBetween,
  inWeek,
  inWindow,
  median,
  minutesBetween,
  summarize,
  toTime,
} from './metrics-time.mjs';
import { AREA_PREFIX, areaLabelsOf } from './tracking.mjs';

/**
 * Cálculo das métricas de engenharia a partir dos dados já normalizados por
 * `metrics-fetch.mjs`; nada aqui fala com o GitHub.
 */

export const FOLLOW_UP_HOURS = 7 * 24;
const FAILED_CONCLUSIONS = new Set(['FAILURE', 'TIMED_OUT', 'STARTUP_FAILURE']);
const FINISHED_CONCLUSIONS = new Set(['SUCCESS', ...FAILED_CONCLUSIONS]);
const BUG_LABEL = 'Bug';
const DOCS_LABEL = 'Docs';
const DOCS_AREA = `${AREA_PREFIX}docs`;
const CORRECTION_TITLE = /^(fix|revert)\b/i;
const CORRECTION_BRANCH = /^(fix|revert)\//;
const PERCENT = 100;

function perWeek(weeks, items, dateOf, measure) {
  return weeks.map((week) =>
    measure(items.filter((item) => inWeek(week, dateOf(item)))),
  );
}

const countOf = (items) => items.length;
const medianOf = (pick) => (items) => median(items.map(pick));

function byTime(dateOf) {
  return (a, b) => toTime(dateOf(a)) - toTime(dateOf(b));
}

export function isCorrection(pullRequest) {
  return (
    pullRequest.labels.includes(BUG_LABEL) ||
    CORRECTION_TITLE.test(pullRequest.title) ||
    CORRECTION_BRANCH.test(pullRequest.branch)
  );
}

export function isBug(issue) {
  return issue.labels.includes(BUG_LABEL) || issue.type === BUG_LABEL;
}

export function mergedPullRequests({ weeks, pullRequests }) {
  return pullRequests
    .filter((pullRequest) => inWindow(weeks, pullRequest.mergedAt))
    .toSorted(byTime((pullRequest) => pullRequest.mergedAt));
}

export function deliveryFrequency(data) {
  const { weeks, releases } = data;
  const merged = mergedPullRequests(data);
  return {
    merges: perWeek(weeks, merged, (pr) => pr.mergedAt, countOf),
    releases: perWeek(weeks, releases, (item) => item.publishedAt, countOf),
    totalMerges: merged.length,
    totalReleases: releases.filter((item) => inWindow(weeks, item.publishedAt))
      .length,
  };
}

export function changeLeadTime(data) {
  const samples = mergedPullRequests(data)
    .filter((pr) => pr.firstCommitAt)
    .map((pr) => ({
      at: pr.mergedAt,
      hours: hoursBetween(pr.firstCommitAt, pr.mergedAt),
    }));
  return {
    weekly: perWeek(
      data.weeks,
      samples,
      (s) => s.at,
      medianOf((s) => s.hours),
    ),
    overall: summarize(samples.map((sample) => sample.hours)),
  };
}

function isDocumentationOnly(pullRequest) {
  return pullRequest.labels.includes(DOCS_LABEL);
}

function codeAreasOf(pullRequest) {
  return areaLabelsOf(pullRequest.labels).filter((area) => area !== DOCS_AREA);
}

function shareCodeArea(previous, correction) {
  const correctionAreas = new Set(codeAreasOf(correction));
  return codeAreasOf(previous).some((area) => correctionAreas.has(area));
}

/**
 * WHY: a correção só pesa contra o merge anterior quando os dois mexem na mesma
 * área de código (`area:*`, sem contar `area:docs`) e o anterior não é só
 * documentação; sem isso, qualquer correção seguinte, de outra área, contava
 * (o #70, de documentação, contou pelo #72).
 */
function followsRelatedCorrection(previous, next) {
  return (
    isCorrection(next) &&
    hoursBetween(previous.mergedAt, next.mergedAt) <= FOLLOW_UP_HOURS &&
    !isDocumentationOnly(previous) &&
    shareCodeArea(previous, next)
  );
}

function failedMerges(merged, mainRuns) {
  const redCommits = new Set(
    mainRuns
      .filter((run) => FAILED_CONCLUSIONS.has(run.conclusion))
      .map((run) => run.commit),
  );
  const failed = new Set(
    merged
      .filter((pr) => redCommits.has(pr.mergeCommit))
      .map((pr) => pr.number),
  );
  for (let index = 1; index < merged.length; index += 1) {
    const previous = merged[index - 1];
    if (followsRelatedCorrection(previous, merged[index])) {
      failed.add(previous.number);
    }
  }
  return failed;
}

export function changeFailureRate(data) {
  const merged = mergedPullRequests(data);
  const failed = failedMerges(merged, data.mainRuns);
  const rate = (items) =>
    items.length === 0
      ? null
      : (items.filter((pr) => failed.has(pr.number)).length / items.length) *
        PERCENT;
  return {
    weekly: perWeek(data.weeks, merged, (pr) => pr.mergedAt, rate),
    overall: rate(merged),
    failed: failed.size,
    total: merged.length,
    failedNumbers: [...failed].toSorted((a, b) => a - b),
  };
}

function redMainEpisodes(mainRuns, now) {
  const finished = mainRuns
    .filter((run) => FINISHED_CONCLUSIONS.has(run.conclusion))
    .toSorted(byTime((run) => run.createdAt));
  const resolved = [];
  let redSince = null;
  for (const run of finished) {
    if (FAILED_CONCLUSIONS.has(run.conclusion)) {
      redSince ??= run.updatedAt;
    } else if (redSince) {
      resolved.push({
        from: redSince,
        to: run.updatedAt,
        hours: hoursBetween(redSince, run.updatedAt),
      });
      redSince = null;
    }
  }
  const open = redSince
    ? { from: redSince, hours: hoursBetween(redSince, now) }
    : null;
  return { resolved, open };
}

export function restoration(data) {
  const { weeks, issues, mainRuns, now } = data;
  const bugs = issues.filter(isBug);
  const resolvedBugs = bugs
    .filter((issue) => inWindow(weeks, issue.closedAt))
    .map((issue) => ({
      number: issue.number,
      hours: hoursBetween(issue.createdAt, issue.closedAt),
    }));
  const openBugs = bugs.filter((issue) => !issue.closedAt);
  const main = redMainEpisodes(
    mainRuns.filter((run) => inWindow(weeks, run.createdAt)),
    now,
  );
  return {
    bugs: {
      resolved: resolvedBugs,
      open: openBugs.map((issue) => issue.number),
      summary: summarize(resolvedBugs.map((bug) => bug.hours)),
    },
    main: {
      resolved: main.resolved,
      open: main.open,
      summary: summarize(main.resolved.map((episode) => episode.hours)),
    },
  };
}

export function ciDuration(data) {
  const samples = data.ciRuns
    .filter(
      (run) =>
        FINISHED_CONCLUSIONS.has(run.conclusion) &&
        inWindow(data.weeks, run.createdAt),
    )
    .map((run) => ({
      at: run.createdAt,
      minutes: minutesBetween(run.createdAt, run.updatedAt),
      failed: FAILED_CONCLUSIONS.has(run.conclusion),
    }));
  return {
    weekly: perWeek(
      data.weeks,
      samples,
      (sample) => sample.at,
      medianOf((sample) => sample.minutes),
    ),
    overall: summarize(samples.map((sample) => sample.minutes)),
    failed: samples.filter((sample) => sample.failed).length,
  };
}

export function firstReview(data) {
  const created = data.pullRequests.filter((pr) =>
    inWindow(data.weeks, pr.createdAt),
  );
  const reviewed = created
    .filter((pr) => pr.firstReviewAt)
    .map((pr) => ({
      at: pr.createdAt,
      hours: Math.max(0, hoursBetween(pr.createdAt, pr.firstReviewAt)),
    }));
  return {
    weekly: perWeek(
      data.weeks,
      reviewed,
      (sample) => sample.at,
      medianOf((sample) => sample.hours),
    ),
    overall: summarize(reviewed.map((sample) => sample.hours)),
    reviewed: reviewed.length,
    withoutReview: created.length - reviewed.length,
    total: created.length,
  };
}

export function activity({ weeks, pullRequests, issues }) {
  return {
    pullRequestsOpened: perWeek(
      weeks,
      pullRequests,
      (pr) => pr.createdAt,
      countOf,
    ),
    pullRequestsMerged: perWeek(
      weeks,
      pullRequests,
      (pr) => pr.mergedAt,
      countOf,
    ),
    issuesOpened: perWeek(weeks, issues, (item) => item.createdAt, countOf),
    issuesClosed: perWeek(weeks, issues, (item) => item.closedAt, countOf),
  };
}

function firstCommitByIssue(pullRequests) {
  const earliest = new Map();
  for (const pr of pullRequests) {
    if (!pr.mergedAt || !pr.firstCommitAt) continue;
    for (const number of pr.closes) {
      const known = earliest.get(number);
      if (!known || toTime(pr.firstCommitAt) < toTime(known)) {
        earliest.set(number, pr.firstCommitAt);
      }
    }
  }
  return earliest;
}

function isOpenAt(pullRequest, instant) {
  const endedAt = pullRequest.mergedAt ?? pullRequest.closedAt;
  return (
    toTime(pullRequest.createdAt) <= instant &&
    !(endedAt && toTime(endedAt) <= instant)
  );
}

export function flow({ weeks, pullRequests, issues, now }) {
  const closed = issues.filter((issue) => inWindow(weeks, issue.closedAt));
  const firstCommits = firstCommitByIssue(pullRequests);
  const lead = closed.map((issue) => ({
    at: issue.closedAt,
    hours: hoursBetween(issue.createdAt, issue.closedAt),
  }));
  const cycle = closed
    .filter((issue) => firstCommits.has(issue.number))
    .map((issue) => ({
      at: issue.closedAt,
      hours: Math.min(
        hoursBetween(firstCommits.get(issue.number), issue.closedAt),
        hoursBetween(issue.createdAt, issue.closedAt),
      ),
    }));
  const weekly = (samples) =>
    perWeek(
      weeks,
      samples,
      (sample) => sample.at,
      medianOf((sample) => sample.hours),
    );
  const wip = weeks.map((week) => {
    const instant = Math.min(week.end.getTime(), toTime(now));
    return pullRequests.filter((pr) => isOpenAt(pr, instant)).length;
  });
  return {
    cycleWeekly: weekly(cycle),
    cycleOverall: summarize(cycle.map((sample) => sample.hours)),
    leadWeekly: weekly(lead),
    leadOverall: summarize(lead.map((sample) => sample.hours)),
    wipWeekly: wip,
  };
}

function lastValueBefore(history, instant) {
  const before = history.filter(
    (point) => toTime(point.at) < instant.getTime(),
  );
  return before.length > 0 ? before.at(-1).value : null;
}

export function sonarSummary(sonar, weeks) {
  if (!sonar) return null;
  if (sonar.error) return { error: sonar.error };
  const history = sonar.coverageHistory.toSorted(byTime((point) => point.at));
  return {
    gate: sonar.gate,
    failedConditions: sonar.failedConditions,
    measures: sonar.measures,
    coverageWeekly: weeks.map((week) => lastValueBefore(history, week.end)),
  };
}

export function calculateMetrics(data) {
  return {
    weeks: data.weeks,
    delivery: deliveryFrequency(data),
    leadTime: changeLeadTime(data),
    failures: changeFailureRate(data),
    restoration: restoration(data),
    ci: ciDuration(data),
    review: firstReview(data),
    activity: activity(data),
    flow: flow(data),
    quality: sonarSummary(data.sonar, data.weeks),
    survey: summarizeSurvey(data.survey, data.weeks),
  };
}
