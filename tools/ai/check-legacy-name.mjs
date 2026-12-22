#!/usr/bin/env node
// Garantia da GH-110: o nome do template de onde o repositório nasceu não volta
// ao código, aos recursos nem aos textos. Só Node, sem dependência: roda no
// `pnpm lint` e no CI.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import { isEntryPoint, report } from './check-cli.mjs';
import { listFiles } from './check-floci-only.mjs';
import { systemGit } from './check-instructions.mjs';

const ROOT = path.resolve(
  path.dirname(fileURLToPath(import.meta.url)),
  '../..',
);

// WHY: o nome é montado por partes para a própria checagem, e o teste dela, não
// citarem o que recusam.
export const LEGACY_NAME = ['play', 'ground'].join('');
const LEGACY_PATTERN = new RegExp(LEGACY_NAME, 'i');

// WHY: dizer de qual template o repositório nasceu é a única citação permitida,
// só nos arquivos que contam essa origem e só nas formas que eles usam. Imagem,
// repositório irmão ou remoto com o nome antigo continuam recusados.
const ORIGIN_REFERENCES = [
  `\`mateusmacedo/${LEGACY_NAME}\``,
  `(https://github.com/mateusmacedo/${LEGACY_NAME})`,
];
const ORIGIN_FILES = new Set([
  'README.md',
  'docs/adr/0026-apps-agrupados-em-backend-e-frontend.md',
]);

function withoutOrigin(file, line) {
  if (!ORIGIN_FILES.has(file)) return line;
  return ORIGIN_REFERENCES.reduce(
    (rest, reference) => rest.replaceAll(reference, ''),
    line,
  );
}

export function linesWithLegacyName(file, text) {
  return text
    .split('\n')
    .map((line, index) => ({ line, number: index + 1 }))
    .filter(({ line }) => LEGACY_PATTERN.test(withoutOrigin(file, line)))
    .map(({ number }) => number);
}

// WHY: o git versiona o destino do link simbólico, e não o conteúdo apontado.
// O arquivo versionado que sumiu do disco não tem conteúdo a conferir.
function versionedText(absolute) {
  const stat = fs.lstatSync(absolute, { throwIfNoEntry: false });
  if (stat?.isSymbolicLink()) return fs.readlinkSync(absolute);
  if (stat?.isFile()) return fs.readFileSync(absolute, 'utf8');
  return '';
}

function problemsIn(root, file) {
  const inPath = LEGACY_PATTERN.test(file)
    ? [`${file}: o caminho usa o nome do template de origem`]
    : [];
  const inText = linesWithLegacyName(
    file,
    versionedText(path.join(root, file)),
  ).map(
    (number) =>
      `${file}:${number}: usa o nome do template de origem; o projeto se chama process-platform`,
  );
  return [...inPath, ...inText];
}

export function checkLegacyName({ root, git = systemGit() }) {
  const { error, files = [] } = listFiles(root, git);
  if (error !== undefined) return { errors: [error], scanned: 0 };
  return {
    errors: files.flatMap((file) => problemsIn(root, file)),
    scanned: files.length,
  };
}

export function runCli({ root, git, log, logError }) {
  const result = checkLegacyName({ root, git });
  return report({ name: 'check-legacy-name', ...result, log, logError });
}

if (isEntryPoint(import.meta.url)) {
  process.exitCode = runCli({ root: ROOT });
}
