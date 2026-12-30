#!/usr/bin/env node
// Garantia do ADR 0046: serviço com efeito próprio consome a exclusão do
// workspace. Efeito próprio é agenda ou fila numa função, fila de entrada no
// barramento ou client de máquina criado; o consumo é o destino do evento no
// Terraform mais o tratamento do tipo no código de produção: o literal, ou a
// constante que o guarda, comparado, num `case`, devolvido por uma função ou
// como chave de um mapa do Go. NOTE: a leitura é por texto, sem parser; outra
// forma de despacho reprova e pede a forma nova aqui. Só Node, sem dependência:
// roda no `pnpm lint` e no CI.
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

const BACKEND = 'apps/backend/';
const DATA_ENV = 'infra/terraform/envs/local/data/main.tf';
const EVENT_TYPE = 'workspace.deleted.v1';

const FUNCTION_EVENT = /^\s*-\s+(schedule|sqs)\s*:(\s|$)/;
const MACHINE_CLIENT = 'cognito-idp:CreateUserPoolClient';
const INBOX_SERVICES = /^[ \t]*inbox_services\s*=\s*\[([^\]]*)\]/m;
const DESTINATIONS = /^[ \t]*"workspace\.deleted\.v1"\s*=\s*\[([^\]]*)\]/m;
const QUOTED = /"([^"]*)"/g;
const PRODUCTION_SOURCE = /(?:\/src\/main\/)|(?:(?<!_test)\.go$)/;
const HASH_COMMENT_SOURCE = /\.(properties|ya?ml)$/;
const DOUBLE_QUOTED = /"(?:[^"\\\n]|\\.)*"/.source;
const SINGLE_QUOTED = /'(?:[^'\\\n]|\\.)*'/.source;
const RAW_STRING = /`[^`]*`/.source;
const BLOCK_COMMENT = /\/\*[\s\S]*?\*\//.source;
const LINE_COMMENT = /\/\/[^\n]*/.source;
const LITERAL = [DOUBLE_QUOTED, SINGLE_QUOTED, RAW_STRING].join('|');
const C_TOKEN = new RegExp(
  `(${LITERAL})|${BLOCK_COMMENT}|${LINE_COMMENT}`,
  'g',
);
const HASH_LINE_COMMENT = /(^|\s)#.*$/gm;
const ESCAPED_EVENT_TYPE = EVENT_TYPE.replaceAll('.', String.raw`\.`);
const EVENT_LITERAL = `["\`]${ESCAPED_EVENT_TYPE}["\`]`;
const EVENT_CONSTANT = new RegExp(
  String.raw`\b([A-Za-z_]\w*)(?:\s+string)?\s*:?=\s*${EVENT_LITERAL}`,
  'g',
);

// WHY: o `access` publica a exclusão, e o `task` só reage a mensagem de
// execução, que o `run` deixa de mandar; o `schedule` dele é o da outbox. A
// exceção de um serviço que perdeu o efeito próprio também reprova, para a
// lista não guardar o que já não vale.
const EXCEPTIONS = new Set(['access', 'task']);

function withoutComments(file, text) {
  if (HASH_COMMENT_SOURCE.test(file)) {
    return text.replace(HASH_LINE_COMMENT, '$1');
  }
  return text.replace(C_TOKEN, (_match, literal) => literal ?? ' ');
}

// WHY: a constante que ninguém trata passava por consumo, e o nome solto não
// basta, porque `Outcome.X` e `Handling.X` repetem o nome de outra classe. Fora
// do arquivo que a declara, ela só vale qualificada pelo dono, ou pelo nome no
// mesmo pacote do Go.
function referenceTo(declaration, file) {
  const owner = declaration.file.endsWith('.go')
    ? path.posix.basename(path.posix.dirname(declaration.file))
    : path.posix.basename(declaration.file, '.java');
  if (declaration.file === file) {
    return String.raw`(?:${owner}\.)?${declaration.name}`;
  }
  const samePackage =
    file.endsWith('.go') &&
    path.posix.dirname(file) === path.posix.dirname(declaration.file);
  if (samePackage) return declaration.name;
  return String.raw`${owner}\.${declaration.name}`;
}

function handlingPattern(references) {
  const ref = String.raw`(?<![\w.])(?:${references.join('|')})(?!\w)`;
  const forms = [
    String.raw`\bcase\s+(?:[\w."]+\s*,\s*)*${ref}`,
    String.raw`${ref}\s*\.\s*equals\(`,
    String.raw`\.equals\(\s*${ref}\s*\)`,
    String.raw`\bequals\(\s*[\w.()]+\s*,\s*${ref}\s*\)`,
    String.raw`[=!]=\s*${ref}`,
    String.raw`${ref}\s*[=!]=`,
    String.raw`\breturn\s+${ref}(?!\s*[.(])`,
    String.raw`[{,]\s*${ref}\s*:`,
  ];
  return new RegExp(forms.join('|'));
}

function treatsType(sources) {
  const declarations = sources.flatMap(({ file, text }) =>
    [...text.matchAll(EVENT_CONSTANT)].map(([, name]) => ({ file, name })),
  );
  return sources.some(({ file, text }) => {
    const references = declarations.map((found) => referenceTo(found, file));
    return handlingPattern([EVENT_LITERAL, ...references]).test(text);
  });
}

function namesIn(list) {
  return new Set([...list.matchAll(QUOTED)].map(([, name]) => name));
}

function isServerlessFile(file) {
  return path.posix.basename(file) === 'serverless.yml';
}

function serverlessSignals(file, text) {
  const signals = [];
  for (const line of withoutComments(file, text).split('\n')) {
    const event = FUNCTION_EVENT.exec(line);
    if (event) signals.push(`evento ${event[1]} em ${file}`);
    if (line.includes(MACHINE_CLIENT)) {
      signals.push(`client de máquina criado em ${file}`);
    }
  }
  return signals;
}

function servicesIn(files) {
  const services = new Map();
  for (const file of files) {
    if (!file.startsWith(BACKEND)) continue;
    const [service, ...rest] = file.slice(BACKEND.length).split('/');
    if (rest.length === 0) continue;
    if (!services.has(service)) services.set(service, []);
    services.get(service).push(file);
  }
  return services;
}

function readText(root, file) {
  const target = path.join(root, file);
  return fs.existsSync(target) ? fs.readFileSync(target, 'utf8') : '';
}

function terraformContract(root) {
  const text = withoutComments('main.tf.yaml', readText(root, DATA_ENV));
  const inbox = INBOX_SERVICES.exec(text);
  const destinations = DESTINATIONS.exec(text);
  if (!inbox || !destinations) {
    return {
      error: `${DATA_ENV}: sem \`inbox_services\` ou sem o destino de "${EVENT_TYPE}"`,
    };
  }
  return {
    inbox: namesIn(inbox[1]),
    destinations: namesIn(destinations[1]),
  };
}

function inspect(root, service, files, contract) {
  const signals = contract.inbox.has(service)
    ? [`fila de entrada em ${DATA_ENV}`]
    : [];
  const sources = [];
  let scanned = 0;
  for (const file of files) {
    const serverless = isServerlessFile(file);
    const production = PRODUCTION_SOURCE.test(file);
    if (!serverless && !production) continue;
    scanned += 1;
    const text = readText(root, file);
    if (serverless) signals.push(...serverlessSignals(file, text));
    if (production) {
      sources.push({ file, text: withoutComments(file, text) });
    }
  }
  return { signals, consumesType: treatsType(sources), scanned };
}

function missingProof(service, consumesType, contract) {
  const missing = [];
  if (!contract.destinations.has(service)) {
    missing.push(`o destino de "${EVENT_TYPE}" em ${DATA_ENV}`);
  }
  if (!consumesType) {
    missing.push(`o tratamento do tipo "${EVENT_TYPE}" no código de produção`);
  }
  return missing;
}

export function checkWorkspaceDeletion({ root, git = systemGit() }) {
  const base = path.resolve(root);
  const listed = listFiles(base, git);
  if (listed.error !== undefined) return { errors: [listed.error], scanned: 0 };
  const contract = terraformContract(base);
  if (contract.error !== undefined) {
    return { errors: [contract.error], scanned: 0 };
  }

  const errors = [];
  const withEffect = new Set();
  let scanned = 0;
  for (const [service, files] of servicesIn(listed.files)) {
    const found = inspect(base, service, files, contract);
    scanned += found.scanned;
    if (found.signals.length === 0) continue;
    withEffect.add(service);
    if (EXCEPTIONS.has(service)) continue;
    const missing = missingProof(service, found.consumesType, contract);
    if (missing.length > 0) {
      errors.push(
        `${BACKEND}${service}: tem efeito próprio (${found.signals[0]}) e não consome a exclusão do workspace: falta ${missing.join(' e ')}`,
      );
    }
  }
  for (const service of EXCEPTIONS) {
    if (!withEffect.has(service)) {
      errors.push(
        `tools/ai/check-workspace-deletion.mjs: a exceção "${service}" não tem mais efeito próprio; remova-a`,
      );
    }
  }
  return { errors, scanned };
}

export function runCli({ root, git, log, logError }) {
  const result = checkWorkspaceDeletion({ root, git });
  return report({
    name: 'check-workspace-deletion',
    ...result,
    log,
    logError,
  });
}

if (isEntryPoint(import.meta.url)) {
  process.exitCode = runCli({ root: ROOT });
}
