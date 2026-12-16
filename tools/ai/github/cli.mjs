import { appendFileSync, readFileSync, realpathSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { pathToFileURL } from 'node:url';
import { parseArgs } from 'node:util';

import { createGitHub, ROOT, runCommand } from './gh.mjs';

const COMMITLINT = path.join(ROOT, 'node_modules', '.bin', 'commitlint');
const COMMITLINT_MARK = '✖';
const COMMITLINT_TOTAL = 'found ';

export function isMain(moduleUrl) {
  return (
    Boolean(process.argv[1]) &&
    moduleUrl === pathToFileURL(path.resolve(process.argv[1])).href
  );
}

function commitlintProblem(line) {
  const text = line.trim();
  if (!text.startsWith(COMMITLINT_MARK)) return null;
  const problem = text.slice(COMMITLINT_MARK.length).trim();
  return problem.startsWith(COMMITLINT_TOTAL) ? null : problem;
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
    .map(commitlintProblem)
    .filter(Boolean);
  return problems.length > 0 ? problems : [(stderr || stdout).trim()];
}

/**
 * Lê o arquivo de corpo pedido na linha de comando só se ele estiver no
 * repositório ou no diretório temporário da máquina, já com os links
 * resolvidos; caminho com `..` é recusado antes de qualquer leitura.
 */
export function readInputFile(file) {
  if (typeof file !== 'string' || file.split(/[\\/]/).includes('..')) {
    throw new Error(`caminho recusado: ${file}`);
  }
  const resolved = realpathSync(file);
  const repository = realpathSync(ROOT);
  const temporary = realpathSync(tmpdir());
  if (
    !resolved.startsWith(`${repository}${path.sep}`) &&
    !resolved.startsWith(`${temporary}${path.sep}`)
  ) {
    throw new Error(
      `o arquivo precisa estar no repositório ou em ${temporary}: ${file}`,
    );
  }
  return readFileSync(resolved, 'utf8');
}

const CONTROL_CHARACTER = /\p{Cc}/gu;

function escapeControl(character) {
  return String.raw`\u${character.codePointAt(0).toString(16).padStart(4, '0')}`;
}

/**
 * WHY: o texto vem de argumentos, arquivos e respostas do GitHub; cada linha
 * sai sozinha e com os caracteres de controle escapados, para uma entrada não
 * forjar linhas da saída nem mandar sequências ao terminal (log injection).
 */
export function printableLines(text) {
  return String(text)
    .split('\n')
    .map((line) => line.replace(CONTROL_CHARACTER, escapeControl));
}

function writeLines(write, text) {
  for (const line of printableLines(text)) {
    write(line);
  }
}

export function defaultDeps() {
  return {
    github: createGitHub(),
    run: runCommand,
    lintHeader,
    readFile: (file) => readInputFile(file),
    log: (text) => writeLines((line) => console.log(line), text),
    error: (text) => writeLines((line) => console.error(line), text),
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
