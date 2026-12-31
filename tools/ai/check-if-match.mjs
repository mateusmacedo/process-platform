#!/usr/bin/env node
/**
 * Toda rota que altera ou remove um registro confere a revisão lida (ADR 0032):
 * o contrato de cada serviço declara o cabeçalho `If-Match`, ou diz em
 * `x-revision-exempt` por que a rota a dispensa.
 */
import { existsSync, readdirSync, readFileSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import { parse } from 'yaml';

import { isEntryPoint, report } from './check-cli.mjs';

const ROOT = path.resolve(
  path.dirname(fileURLToPath(import.meta.url)),
  '../..',
);
const BACKEND = 'apps/backend';
const CHANGE_METHODS = ['put', 'patch', 'delete'];
const EXEMPTION = 'x-revision-exempt';

// WHY: a lista é explícita para um contrato apagado ou movido reprovar, em vez
// de a checagem passar por não ter o que ler.
const SERVICES = [
  'access',
  'assistance',
  'board',
  'integration',
  'process',
  'run',
  'task',
];

// WHY: as rotas do BFF são de login, senha e telemetria do navegador, e não
// alteram registro de domínio.
const OUT_OF_SCOPE = new Set(['backoffice-bff']);

/** Os `POST` que alteram um registro existente, e não criam um novo. */
export const CHANGING_POSTS = {
  task: ['/v1/workspaces/{workspaceId}/tasks/{taskId}/assignments'],
};

const contractFile = (service) => `${BACKEND}/${service}/openapi/openapi.yaml`;

function servicesIn(root) {
  const folder = path.join(root, BACKEND);
  const found = existsSync(folder) ? readdirSync(folder) : [];
  const withContract = found.filter((service) =>
    existsSync(path.join(root, contractFile(service))),
  );
  return [...new Set([...SERVICES, ...withContract])]
    .filter((service) => !OUT_OF_SCOPE.has(service))
    .sort((first, second) => first.localeCompare(second));
}

function readContract(root, service) {
  const file = path.join(root, contractFile(service));
  if (!existsSync(file)) return { error: 'contrato não encontrado' };
  try {
    return { document: parse(readFileSync(file, 'utf8')) };
  } catch (error) {
    return { error: `contrato ilegível: ${error.message.split('\n')[0]}` };
  }
}

function resolve(document, parameter) {
  if (parameter.$ref === undefined) return parameter;
  let node = document;
  for (const segment of parameter.$ref.replace('#/', '').split('/')) {
    node = node?.[segment];
  }
  return node ?? {};
}

const isRevisionHeader = (parameter) =>
  parameter.name?.toLowerCase() === 'if-match' && parameter.in === 'header';

const isReason = (value) => typeof value === 'string' && value.trim() !== '';

function routeError({ document, item, method, url }) {
  const operation = item[method];
  const parameters = [
    ...(item.parameters ?? []),
    ...(operation.parameters ?? []),
  ];
  const conditional = parameters.some((parameter) =>
    isRevisionHeader(resolve(document, parameter)),
  );
  const route = `${method.toUpperCase()} ${url}`;
  if (conditional) return undefined;
  if (!Object.hasOwn(operation, EXEMPTION)) {
    return `${route} altera sem declarar o cabeçalho If-Match`;
  }
  return isReason(operation[EXEMPTION])
    ? undefined
    : `${route} dispensa a revisão sem motivo em "${EXEMPTION}"`;
}

function changingRoutes(document, posts) {
  const paths = Object.entries(document?.paths ?? {});
  return paths.flatMap(([url, item]) => {
    const methods = posts.includes(url)
      ? [...CHANGE_METHODS, 'post']
      : CHANGE_METHODS;
    return methods
      .filter((method) => item[method] !== undefined)
      .map((method) => ({ document, item, method, url }));
  });
}

function missingPosts(document, posts) {
  return posts
    .filter((url) => document?.paths?.[url]?.post === undefined)
    .map(
      (url) => `POST ${url} está em CHANGING_POSTS e não existe no contrato`,
    );
}

function checkService(root, service, posts) {
  const contract = readContract(root, service);
  if (contract.error !== undefined) return [contract.error];
  const { document } = contract;
  if (Object.keys(document?.paths ?? {}).length === 0) {
    return ['contrato sem nenhuma rota'];
  }
  const refused = changingRoutes(document, posts)
    .map(routeError)
    .filter((error) => error !== undefined);
  return [...refused, ...missingPosts(document, posts)];
}

export function checkIfMatch({ root, changingPosts = CHANGING_POSTS }) {
  const base = path.resolve(root);
  const services = servicesIn(base);
  const errors = services.flatMap((service) =>
    checkService(base, service, changingPosts[service] ?? []).map(
      (error) => `${contractFile(service)}: ${error}`,
    ),
  );
  for (const service of Object.keys(changingPosts)) {
    if (!services.includes(service)) {
      errors.push(
        `CHANGING_POSTS cita "${service}", que não tem contrato conferido`,
      );
    }
  }
  return { errors, scanned: services.length };
}

export function runCli({ root, changingPosts, log, logError }) {
  const result = checkIfMatch({ root, changingPosts });
  return report({ name: 'check-if-match', ...result, log, logError });
}

if (isEntryPoint(import.meta.url)) {
  process.exitCode = runCli({ root: ROOT });
}
