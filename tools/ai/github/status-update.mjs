#!/usr/bin/env node
import { defaultDeps, isMain, parseCli } from './cli.mjs';
import { formatProblems, PROJECT } from './tracking.mjs';

export const STATUS_UPDATE_STATUSES = [
  'INACTIVE',
  'ON_TRACK',
  'AT_RISK',
  'OFF_TRACK',
  'COMPLETE',
];
export const STATUS_UPDATE_SECTIONS = ['Feito', 'Próximos marcos', 'Riscos'];

const OPTIONS = {
  status: { type: 'string' },
  start: { type: 'string' },
  target: { type: 'string' },
  'body-file': { type: 'string' },
  'dry-run': { type: 'boolean', default: false },
  help: { type: 'boolean', default: false },
};

const SECTION_LIST = STATUS_UPDATE_SECTIONS.map((section) =>
  JSON.stringify(section),
).join(', ');

export const USAGE = String.raw`Uso: node tools/ai/github/status-update.mjs \
  --status <${STATUS_UPDATE_STATUSES.join('|')}> --start <AAAA-MM-DD> \
  --target <AAAA-MM-DD> --body-file <arquivo.md> [--dry-run]

Publica um status update no Project ${PROJECT.number}, a cada entrega fechada e a
cada mudança de cronograma (rule github-tracking). O corpo, em Markdown, traz as
seções ${SECTION_LIST} (título ou linha em
negrito), com os números das issues e dos PRs. Recusa, sem publicar, quando
falta corpo, seção, status ou data.
--dry-run confere tudo e mostra o que seria publicado.`;

function isDate(value) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value ?? '')) return false;
  const date = new Date(`${value}T00:00:00Z`);
  return !Number.isNaN(date.getTime()) && date.toISOString().startsWith(value);
}

const BOLD = '**';
const MAX_HEADING_LEVEL = 4;

function headingText(text) {
  const level = text.length - text.replace(/^#+/, '').length;
  if (level === 0 || level > MAX_HEADING_LEVEL || text[level] !== ' ') {
    return null;
  }
  return text.slice(level).trim();
}

function sectionTitle(line) {
  const text = line.trim().replace(/:$/, '').trimEnd();
  if (
    text.length > 2 * BOLD.length &&
    text.startsWith(BOLD) &&
    text.endsWith(BOLD)
  ) {
    return text.slice(BOLD.length, -BOLD.length);
  }
  return headingText(text);
}

function hasSection(body, section) {
  return body.split('\n').some((line) => sectionTitle(line) === section);
}

function dateProblems({ start, target }) {
  const problems = [];
  if (!isDate(start)) problems.push('--start deve ser uma data AAAA-MM-DD');
  if (!isDate(target)) problems.push('--target deve ser uma data AAAA-MM-DD');
  if (isDate(start) && isDate(target) && start > target) {
    problems.push('--start vem depois de --target');
  }
  return problems;
}

export function validateStatusUpdate(values, body) {
  const problems = [];
  if (!STATUS_UPDATE_STATUSES.includes(values.status)) {
    problems.push(
      `--status deve ser um de: ${STATUS_UPDATE_STATUSES.join(', ')}`,
    );
  }
  problems.push(...dateProblems(values));
  if (!body?.trim()) {
    problems.push('falta o corpo: --body-file com o texto do status update');
    return problems;
  }
  for (const section of STATUS_UPDATE_SECTIONS) {
    if (!hasSection(body, section)) {
      problems.push(`o corpo não tem a seção "${section}"`);
    }
  }
  return problems;
}

function readBody(path, readFile) {
  if (!path) return { body: null, problems: [] };
  try {
    return { body: readFile(path), problems: [] };
  } catch (error) {
    return {
      body: null,
      problems: [`não foi possível ler --body-file: ${error.message}`],
    };
  }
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
  const problems = [...readProblems, ...validateStatusUpdate(values, body)];
  if (problems.length > 0) {
    deps.error(formatProblems('O status update não foi publicado:', problems));
    return 2;
  }
  const summary = `${values.status}, de ${values.start} a ${values.target}`;
  if (values['dry-run']) {
    deps.log(
      `Tudo certo para publicar no Project ${PROJECT.number}: ${summary}.`,
    );
    return 0;
  }
  try {
    deps.github.createStatusUpdate({
      status: values.status,
      startDate: values.start,
      targetDate: values.target,
      body: body.trim(),
    });
  } catch (error) {
    deps.error(`O status update não foi publicado: ${error.message}`);
    return 1;
  }
  deps.log(`Status update publicado no Project ${PROJECT.number}: ${summary}.`);
  return 0;
}

if (isMain(import.meta.url)) process.exitCode = main(process.argv.slice(2));
