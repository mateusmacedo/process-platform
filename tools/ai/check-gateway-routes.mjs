#!/usr/bin/env node
/**
 * Toda rota do contrato OpenAPI de um serviço em Lambda está nos eventos do
 * `serverless.yml` dele.
 *
 * WHY: quem recebe a chamada é o gateway, que responde 404 para a rota que não
 * conhece; o teste do serviço não passa por ele, e o e2e o simula.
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

/** WHY: o BFF atende o painel em container; na Lambda dele fica só a sessão. */
const SERVED_BY_CONTAINER = new Set(['backoffice-bff']);

const contractFile = (service) => `${BACKEND}/${service}/openapi/openapi.yaml`;
const serverlessFile = (service) => `${BACKEND}/${service}/serverless.yml`;

function servicesIn(root) {
  const folder = path.join(root, BACKEND);
  const services = existsSync(folder) ? readdirSync(folder) : [];
  return services
    .filter((service) => !SERVED_BY_CONTAINER.has(service))
    .filter((service) =>
      [contractFile(service), serverlessFile(service)].every((file) =>
        existsSync(path.join(root, file)),
      ),
    )
    .sort((first, second) => first.localeCompare(second));
}

const readYaml = (root, file) =>
  parse(readFileSync(path.join(root, file), 'utf8'), { logLevel: 'silent' });

const routeOf = (method, url) => `${method.toUpperCase()} ${url}`;

const contractRoutes = (document) =>
  Object.entries(document?.paths ?? {}).flatMap(([url, item]) =>
    METHODS.filter((method) => item[method] !== undefined).map((method) =>
      routeOf(method, url),
    ),
  );

function gatewayRoutes(document) {
  const events = Object.values(document?.functions ?? {}).flatMap(
    (handler) => handler.events ?? [],
  );
  return new Set(
    events
      .filter((event) => event.httpApi !== undefined)
      .map(({ httpApi }) => routeOf(httpApi.method, httpApi.path)),
  );
}

function checkService(root, service) {
  const known = gatewayRoutes(readYaml(root, serverlessFile(service)));
  return contractRoutes(readYaml(root, contractFile(service)))
    .filter((route) => !known.has(route))
    .map(
      (route) =>
        `${serverlessFile(service)}: ${route} está no contrato e falta nos eventos do gateway`,
    );
}

export function checkGatewayRoutes({ root }) {
  const base = path.resolve(root);
  const services = servicesIn(base);
  const errors =
    services.length === 0
      ? [`nenhum serviço com contrato e serverless.yml em ${BACKEND}`]
      : services.flatMap((service) => checkService(base, service));
  return { errors, scanned: services.length };
}

export function runCli({ root, log, logError }) {
  const result = checkGatewayRoutes({ root });
  return report({ name: 'check-gateway-routes', ...result, log, logError });
}

if (isEntryPoint(import.meta.url)) {
  process.exitCode = runCli({ root: ROOT });
}
