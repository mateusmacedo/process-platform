import { appendFileSync, readFileSync } from 'node:fs';
import path from 'node:path';
import { pathToFileURL } from 'node:url';
import { parseArgs } from 'node:util';

import { createGitHub, ROOT, runCommand } from './gh.mjs';

const COMMITLINT = path.join(ROOT, 'node_modules', '.bin', 'commitlint');
const COMMITLINT_PROBLEM = /^✖\s+(.+)$/;
const COMMITLINT_TOTAL = /^found \d+ problems/;

export function isMain(moduleUrl) {
  return (
    Boolean(process.argv[1]) &&
    moduleUrl === pathToFileURL(path.resolve(process.argv[1])).href
  );
}

/**
 * Erros do commitlint do repositório (os mesmos tipos e scopes do hook
 * `commit-msg`) para um cabeçalho de commit.
 */
export function lintHeader(header, run = runCommand) {
  const { status, stdout, stderr } = run(COMMITLINT, [], {
    input: header,
    cwd: ROOT,
  });
  if (status === 0) return [];
  const problems = `${stdout}\n${stderr}`
    .split('\n')
    .map((line) => COMMITLINT_PROBLEM.exec(line.trim())?.[1])
    .filter((problem) => problem && !COMMITLINT_TOTAL.test(problem));
  return problems.length > 0 ? problems : [(stderr || stdout).trim()];
}

export function defaultDeps() {
  return {
    github: createGitHub(),
    run: runCommand,
    lintHeader,
    readFile: (file) => readFileSync(file, 'utf8'),
    log: (text) => console.log(text),
    error: (text) => console.error(text),
    summary: (text) => {
      if (process.env.GITHUB_STEP_SUMMARY) {
        appendFileSync(process.env.GITHUB_STEP_SUMMARY, `${text}\n`);
      }
    },
  };
}

/**
 * `parseArgs` que devolve o erro de uso como mensagem, em vez de lançar.
 */
export function parseCli(argv, options) {
  try {
    return { values: parseArgs({ args: argv, options, strict: true }).values };
  } catch (error) {
    return { usageError: error.message };
  }
}

export function isPositiveInteger(value) {
  return /^[1-9]\d*$/.test(value ?? '');
}
