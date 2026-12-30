#!/usr/bin/env node
/**
 * Toda rota que grava exige `Idempotency-Key` (ADR 0032): o contrato de cada
 * serviço marca o parâmetro como obrigatório, ou diz em `x-idempotency-exempt`
 * por que a rota dispensa a chave.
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
const WRITE_METHODS = ['post', 'put', 'patch', 'delete'];
const EXEMPTION = 'x-idempotency-exempt';

// WHY: a lista é explícita para um contrato apagado ou movido reprovar, em vez
// de a checagem passar por não ter o que ler.
const SERVICES = ['access', 'board', 'integration', 'process', 'run', 'task'];

// WHY: as rotas do BFF são de login, senha e telemetria do navegador, e não
// gravam registro de domínio.
const OUT_OF_SCOPE = new Set(['backoffice-bff']);

const PROCESS = '#325: o process ainda não usa a chave nesta rota';
const UNDECIDED =
  '#325: decidir entre a chave e a dispensa escrita no contrato';

const WORKSPACE = '/v1/workspaces/{workspaceId}';
const CONNECTION = `${WORKSPACE}/connections/{connectionId}`;
const PARTNER = `${WORKSPACE}/partners/{partnerId}`;
const DEFINITION = `${WORKSPACE}/processes/{processId}`;

const pendingWith = (reason, routes) =>
  Object.fromEntries(routes.map((route) => [route, reason]));

/** Rotas que ainda não cumprem; a que passa a cumprir sai daqui. */
export const PENDING = {
  board: pendingWith(UNDECIDED, [
    `POST ${WORKSPACE}/boards/{boardId}/automations/{automationId}/test-runs`,
  ]),
  process: pendingWith(PROCESS, [
    `POST ${WORKSPACE}/connections`,
    `PATCH ${CONNECTION}`,
    `DELETE ${CONNECTION}`,
    `POST ${WORKSPACE}/partners`,
    `PATCH ${PARTNER}`,
    `DELETE ${PARTNER}`,
    `POST ${WORKSPACE}/processes`,
    `PATCH ${DEFINITION}`,
    `POST ${DEFINITION}/archive`,
    `POST ${DEFINITION}/contract-readings`,
    `PUT ${DEFINITION}/draft`,
    `POST ${DEFINITION}/restore`,
    `POST ${DEFINITION}/simulations`,
    `POST ${DEFINITION}/validations`,
    `POST ${DEFINITION}/versions/{number}/deactivation`,
    `POST ${WORKSPACE}/schema-conversions`,
  ]),
  run: pendingWith(UNDECIDED, [
    `POST ${WORKSPACE}/migration-batches/{batchId}/cancellations`,
    `POST ${WORKSPACE}/migration-plans`,
    `PATCH ${WORKSPACE}/migration-plans/{planId}`,
  ]),
  task: pendingWith(UNDECIDED, [
    `POST ${WORKSPACE}/tasks/{taskId}/field-checks`,
  ]),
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
    const document = parse(readFileSync(file, 'utf8'));
    return { document };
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

const isRequiredKey = (parameter) =>
  parameter.name?.toLowerCase() === 'idempotency-key' &&
  parameter.in === 'header' &&
  parameter.required === true;

function writeRoutes(document) {
  const routes = [];
  for (const [url, item] of Object.entries(document?.paths ?? {})) {
    for (const method of WRITE_METHODS) {
      const operation = item[method];
      if (operation === undefined) continue;
      const parameters = [
        ...(item.parameters ?? []),
        ...(operation.parameters ?? []),
      ];
      const keyed = parameters.some((parameter) =>
        isRequiredKey(resolve(document, parameter)),
      );
      routes.push({
        name: `${method.toUpperCase()} ${url}`,
        keyed,
        exempt: Object.hasOwn(operation, EXEMPTION),
        reason: operation[EXEMPTION],
      });
    }
  }
  return routes;
}

const isReason = (value) => typeof value === 'string' && value.trim() !== '';

function routeError(route, pending) {
  if (route.keyed) return undefined;
  if (route.exempt) {
    return isReason(route.reason)
      ? undefined
      : `${route.name} dispensa a chave sem motivo em "${EXEMPTION}"`;
  }
  if (!Object.hasOwn(pending, route.name)) {
    return `${route.name} grava sem exigir o cabeçalho Idempotency-Key`;
  }
  return isReason(pending[route.name])
    ? undefined
    : `${route.name} está pendente sem motivo`;
}

function stalePending(routes, pending) {
  const stillPending = new Set(
    routes
      .filter((route) => !route.keyed && !route.exempt)
      .map((route) => route.name),
  );
  return Object.keys(pending)
    .filter((name) => !stillPending.has(name))
    .map((name) => `${name} está em PENDING e não precisa; remova a entrada`);
}

function checkService(root, service, pending) {
  const contract = readContract(root, service);
  if (contract.error !== undefined) return [contract.error];
  const routes = writeRoutes(contract.document);
  if (routes.length === 0) return ['contrato sem nenhuma rota de gravação'];
  const refused = routes
    .map((route) => routeError(route, pending))
    .filter((error) => error !== undefined);
  return [...refused, ...stalePending(routes, pending)];
}

export function checkIdempotency({ root, pending = PENDING }) {
  const base = path.resolve(root);
  const services = servicesIn(base);
  const errors = services.flatMap((service) =>
    checkService(base, service, pending[service] ?? {}).map(
      (error) => `${contractFile(service)}: ${error}`,
    ),
  );
  for (const service of Object.keys(pending)) {
    if (!services.includes(service)) {
      errors.push(`PENDING cita "${service}", que não tem contrato conferido`);
    }
  }
  return { errors, scanned: services.length };
}

export function runCli({ root, pending, log, logError }) {
  const result = checkIdempotency({ root, pending });
  return report({ name: 'check-idempotency', ...result, log, logError });
}

if (isEntryPoint(import.meta.url)) {
  process.exitCode = runCli({ root: ROOT });
}
