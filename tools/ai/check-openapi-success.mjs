#!/usr/bin/env node
/**
 * Toda operação dos contratos OpenAPI dos serviços declara a resposta de
 * sucesso.
 *
 * WHY: no Quarkus, declarar só o erro (`@APIResponse` com `503`, por exemplo)
 * apaga o `200` que a extensão escreveria sozinha, e o contrato passa a dizer
 * que a rota nunca dá certo.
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
const METHODS = ['get', 'post', 'put', 'patch', 'delete'];
const SUCCESS = /^[23]/;

const contractFile = (service) => `${BACKEND}/${service}/openapi/openapi.yaml`;

function contractsIn(root) {
  const folder = path.join(root, BACKEND);
  const services = existsSync(folder) ? readdirSync(folder) : [];
  return services
    .map(contractFile)
    .filter((file) => existsSync(path.join(root, file)))
    .sort((first, second) => first.localeCompare(second));
}

const declaresSuccess = (operation) =>
  Object.keys(operation.responses ?? {}).some((status) => SUCCESS.test(status));

function withoutSuccess(document) {
  return Object.entries(document?.paths ?? {}).flatMap(([url, item]) =>
    METHODS.filter(
      (method) => item[method] !== undefined && !declaresSuccess(item[method]),
    ).map((method) => `${method.toUpperCase()} ${url}`),
  );
}

function checkContract(root, file) {
  const document = parse(readFileSync(path.join(root, file), 'utf8'));
  return withoutSuccess(document).map(
    (route) => `${file}: ${route} não declara a resposta de sucesso`,
  );
}

export function checkOpenApiSuccess({ root }) {
  const base = path.resolve(root);
  const files = contractsIn(base);
  const errors =
    files.length === 0
      ? [`nenhum contrato encontrado em ${BACKEND}`]
      : files.flatMap((file) => checkContract(base, file));
  return { errors, scanned: files.length };
}

export function runCli({ root, log, logError }) {
  const result = checkOpenApiSuccess({ root });
  return report({ name: 'check-openapi-success', ...result, log, logError });
}

if (isEntryPoint(import.meta.url)) {
  process.exitCode = runCli({ root: ROOT });
}
