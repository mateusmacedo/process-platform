import { spawnSync } from 'node:child_process';
import { mkdirSync, mkdtempSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

import { describe, expect, it, vi } from 'vitest';

import { envWithoutRepositoryVars } from './check-instructions.mjs';
import { checkWorkspaceDeletion, runCli } from './check-workspace-deletion.mjs';

const REPOSITORY = join(dirname(fileURLToPath(import.meta.url)), '../..');
const DATA_ENV = 'infra/terraform/envs/local/data/main.tf';

const lines = (...entries) => `${entries.join('\n')}\n`;

const dataEnv = ({ inbox = [], destinations = [] } = {}) => {
  const list = (names) => names.map((name) => `"${name}"`).join(', ');
  return lines(
    'locals {',
    `  inbox_services = [${list(inbox)}]`,
    '  message_destinations = {',
    `    "workspace.deleted.v1" = [${list(destinations)}]`,
    '  }',
    '}',
  );
};

const scheduled = lines(
  'functions:',
  '  sweep:',
  '    events:',
  '      - schedule: rate(1 minute)',
);

const queued = lines(
  'functions:',
  '  commands:',
  '    events:',
  '      - sqs:',
  '          arn: x',
);

const declaration = '  static final String TYPE = "workspace.deleted.v1";';

const unused = lines('class Route {', declaration, '}');

const route = lines(
  'class Route {',
  declaration,
  '  boolean handles(String type) { return TYPE.equals(type); }',
  '}',
);

const exceptions = {
  'apps/backend/access/consumer/serverless.yml': scheduled,
  'apps/backend/task/consumer/serverless.yml': scheduled,
};

const assistance = 'apps/backend/assistance';
const serverlessFile = `${assistance}/consumer/serverless.yml`;
const routeFile = `${assistance}/src/main/java/Route.java`;

function newRepo(files, data = dataEnv()) {
  const root = mkdtempSync(join(tmpdir(), 'check-workspace-deletion-'));
  spawnSync('git', ['init', '-q'], {
    cwd: root,
    env: envWithoutRepositoryVars('git'),
  });
  const all = { ...exceptions, [DATA_ENV]: data, ...files };
  for (const [file, content] of Object.entries(all)) {
    mkdirSync(dirname(join(root, file)), { recursive: true });
    writeFileSync(join(root, file), content);
  }
  return root;
}

const errorsIn = (files, data) =>
  checkWorkspaceDeletion({ root: newRepo(files, data) }).errors;

const consuming = dataEnv({ destinations: ['assistance'] });

describe('checkWorkspaceDeletion', () => {
  it('reprova o consumidor de fila sem o destino do evento', () => {
    const errors = errorsIn({
      [serverlessFile]: queued,
      [routeFile]: route,
    });

    expect(errors).toHaveLength(1);
    expect(errors[0]).toContain(assistance);
    expect(errors[0]).toContain(`evento sqs em ${serverlessFile}`);
    expect(errors[0]).toContain('falta o destino');
    expect(errors[0]).not.toContain('código de produção');
  });

  it('reprova o destino sem o tipo no código, e o comentário não conta', () => {
    const errors = errorsIn(
      {
        [serverlessFile]: scheduled,
        [routeFile]: lines(
          '// consome "workspace.deleted.v1"',
          '/* workspace.deleted.v1 */',
          'class Route { String u = "http://x"; }',
        ),
        [`${assistance}/src/main/resources/application.properties`]: lines(
          '# workspace.deleted.v1',
        ),
        [`${assistance}/src/test/java/RouteTest.java`]: route,
        [`${assistance}/cmd/route_test.go`]: 'var t = "workspace.deleted.v1"',
      },
      consuming,
    );

    expect(errors).toHaveLength(1);
    expect(errors[0]).toContain('código de produção');
    expect(errors[0]).not.toContain('falta o destino');
  });

  it('aprova o serviço com o destino e o tipo no código', () => {
    const errors = errorsIn(
      { [serverlessFile]: queued, [routeFile]: route },
      consuming,
    );

    expect(errors).toEqual([]);
  });

  it('aceita o tipo num arquivo Go de produção', () => {
    const errors = errorsIn(
      {
        [serverlessFile]: queued,
        [`${assistance}/internal/core/route.go`]: lines(
          'const deleted = "workspace.deleted.v1"',
          'func handles(t string) bool { return t == deleted }',
        ),
      },
      consuming,
    );

    expect(errors).toEqual([]);
  });

  it.each([
    ['a constante Java sem uso', 'Route.java', unused],
    [
      'a constante Go sem uso',
      'route.go',
      'const deleted = "workspace.deleted.v1"',
    ],
    [
      'o homônimo de outra classe',
      'Route.java',
      lines(
        'class Route {',
        '  static final String TYPE = "workspace.deleted.v1";',
        '  boolean done(String detail) { return Handling.TYPE.equals(detail); }',
        '}',
      ),
    ],
    [
      'a constante só escrita no log',
      'Route.java',
      lines(
        'class Route {',
        '  static final String TYPE = "workspace.deleted.v1";',
        '  void start() { LOG.info(TYPE); }',
        '}',
      ),
    ],
  ])('reprova %s', (_case, name, content) => {
    const errors = errorsIn(
      { [serverlessFile]: queued, [`${assistance}/src/main/${name}`]: content },
      consuming,
    );

    expect(errors).toEqual([expect.stringContaining('tratamento do tipo')]);
  });

  it.each([
    [
      'o literal devolvido pela rota',
      {
        'Route.java':
          'class R { String type() { return "workspace.deleted.v1"; } }',
      },
    ],
    [
      'a constante num case',
      {
        'Route.java': lines(
          'class Route {',
          '  static final String TYPE = "workspace.deleted.v1";',
          '  void on(String t) { switch (t) { case TYPE -> close(); } }',
          '}',
        ),
      },
    ],
    [
      'a constante comparada em outra classe',
      {
        'Route.java': unused,
        'Message.java': lines(
          'class Message {',
          '  boolean other(String t) { return !Route.TYPE.equals(t); }',
          '}',
        ),
      },
    ],
    [
      'a constante Go como chave do mapa de rotas',
      {
        'route.go': lines(
          'const deleted = "workspace.deleted.v1"',
          'var routes = map[string]handler{deleted: closeWorkspace}',
        ),
      },
    ],
  ])('aprova %s', (_case, sources) => {
    const files = { [serverlessFile]: queued };
    for (const [name, content] of Object.entries(sources)) {
      files[`${assistance}/src/main/${name}`] = content;
    }

    expect(errorsIn(files, consuming)).toEqual([]);
  });

  it('não toma a ação do IAM nem a fila de falhas por evento', () => {
    const errors = errorsIn({
      [serverlessFile]: lines(
        'provider:',
        '  iam:',
        '    role:',
        '      statements:',
        '        - Action:',
        '            - sqs:SendMessage',
        'functions:',
        '  stream:',
        '    events:',
        '      - stream:',
        '          destinations:',
        '            onFailure:',
        '              type: sqs',
        '# - schedule: rate(1 minute)',
      ),
    });

    expect(errors).toEqual([]);
  });

  it('reprova o worker sem função que tem fila de entrada', () => {
    const errors = errorsIn(
      { [`${assistance}/src/main/java/Worker.java`]: 'class Worker {}' },
      dataEnv({ inbox: ['assistance'] }),
    );

    expect(errors).toHaveLength(1);
    expect(errors[0]).toContain('fila de entrada');
  });

  it('reprova o serviço que cria client de máquina', () => {
    const errors = errorsIn({
      [`${assistance}/serverless.yml`]: lines(
        '            - cognito-idp:CreateUserPoolClient',
      ),
    });

    expect(errors).toHaveLength(1);
    expect(errors[0]).toContain('client de máquina');
  });

  it('reprova a exceção de um serviço sem efeito próprio', () => {
    const errors = errorsIn({
      'apps/backend/task/consumer/serverless.yml': lines('service: task'),
    });

    expect(errors).toEqual([expect.stringContaining('exceção "task"')]);
  });

  it('reprova quando o Terraform não traz o contrato', () => {
    const errors = errorsIn({}, lines('locals {}'));

    expect(errors).toEqual([expect.stringContaining(DATA_ENV)]);
  });

  it('reprova fora de um repositório git', () => {
    const root = mkdtempSync(join(tmpdir(), 'check-workspace-deletion-'));

    expect(checkWorkspaceDeletion({ root }).errors).toHaveLength(1);
    expect(checkWorkspaceDeletion({ root, git: null }).errors).toHaveLength(1);
  });

  it('não acha problema no repositório', () => {
    expect(checkWorkspaceDeletion({ root: REPOSITORY }).errors).toEqual([]);
  });
});

describe('runCli', () => {
  it('devolve 0 sem problema e 1 com problema', () => {
    const log = vi.fn();
    const logError = vi.fn();
    const passing = newRepo({});
    const failing = newRepo({ [serverlessFile]: queued });

    expect(runCli({ root: passing, log, logError })).toBe(0);
    expect(runCli({ root: failing, log, logError })).toBe(1);
    expect(logError).toHaveBeenCalled();
  });
});
