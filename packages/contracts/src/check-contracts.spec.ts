import { join } from 'node:path';
import { describe, expect, it, vi } from 'vitest';
import { checkContracts, main } from './check-contracts.js';
import {
  type ContractFile,
  type ContractSources,
  readContractSources,
} from './contract-sources.js';

interface SchemaOverrides {
  readonly message?: string;
  readonly schema?: Record<string, unknown>;
}

const PROJECT_ROOT = join(import.meta.dirname, '..');
const MESSAGE = 'thing.happened.v1';
const SCHEMA_PATH = `schemas/${MESSAGE}.json`;
const VALID_PATH = `examples/${MESSAGE}/valid/ok.json`;
const INVALID_PATH = `examples/${MESSAGE}/invalid/without-name.json`;
const MISSING_ROOT = join(PROJECT_ROOT, 'does-not-exist');
const MESSAGE_PARTS = ['type', 'body'];
const PUBLISHING_SERVICES = ['access', 'board', 'integration', 'run', 'task'];
const { activities: PROJECT_ACTIVITIES, agentProfiles: PROJECT_PROFILES } =
  readContractSources(PROJECT_ROOT);
// WHY: cargas públicas que não são mensagens do barramento: ficam em schemas/
// para serem validadas por nome, mas não seguem o envelope comum nem têm origin.
const NON_BUS_PAYLOADS = ['integration.webhook-event.v1'];
const BUS_SCHEMAS = readContractSources(PROJECT_ROOT).schemas.filter(
  (schema) =>
    !NON_BUS_PAYLOADS.some((name) => schema.path === `schemas/${name}.json`),
);

interface EnvelopeProperty {
  readonly name: string;
  readonly definition: Record<string, unknown>;
}

function schemaFor(overrides: SchemaOverrides = {}): Record<string, unknown> {
  const message = overrides.message ?? MESSAGE;
  return {
    $schema: 'https://json-schema.org/draft/2020-12/schema',
    $id: `urn:process-platform:contracts:${message}`,
    type: 'object',
    required: ['type', 'name'],
    properties: {
      type: { const: message },
      name: { type: 'string', minLength: 1 },
    },
    ...overrides.schema,
  };
}

interface JsonFile {
  readonly path: string;
  /** O valor que vira o texto JSON do arquivo. */
  readonly value: unknown;
}

function file({ path, value }: JsonFile): ContractFile {
  return { path, text: JSON.stringify(value) };
}

function sources(changes: Partial<ContractSources> = {}): ContractSources {
  return {
    schemas: [file({ path: SCHEMA_PATH, value: schemaFor() })],
    examples: [
      file({ path: VALID_PATH, value: { type: MESSAGE, name: 'ok' } }),
      file({ path: INVALID_PATH, value: { type: MESSAGE } }),
    ],
    activities: PROJECT_ACTIVITIES,
    agentProfiles: PROJECT_PROFILES,
    ...changes,
  };
}

function messagesOf(input: ContractSources): string[] {
  const report = checkContracts(input);
  const messages: string[] = [];
  for (const problem of report.problems) {
    messages.push(`${problem.path}: ${problem.message}`);
  }
  return messages;
}

// WHY: a descrição acompanha o agregado de cada mensagem, e o `origin` é
// fixo no serviço que publica; o resto da definição é o envelope comum.
function structureOf({
  name,
  definition,
}: EnvelopeProperty): Record<string, unknown> {
  const varying =
    name === 'origin' ? ['description', 'const'] : ['description'];
  const structure: Record<string, unknown> = {};
  for (const [keyword, value] of Object.entries(definition)) {
    if (!varying.includes(keyword)) {
      structure[keyword] = value;
    }
  }
  return structure;
}

function envelopeOf(schema: ContractFile): Record<string, unknown> {
  const parsed = JSON.parse(schema.text);
  const properties = parsed.properties as Record<
    string,
    Record<string, unknown>
  >;
  const envelope: Record<string, unknown> = {};
  for (const [name, definition] of Object.entries(properties)) {
    if (!MESSAGE_PARTS.includes(name)) {
      envelope[name] = structureOf({ name, definition });
    }
  }
  return { required: parsed.required, properties: envelope };
}

describe('contratos do projeto', () => {
  it('aceita cada esquema com os exemplos válidos e recusa os inválidos', () => {
    const report = checkContracts(readContractSources(PROJECT_ROOT));

    expect(report.problems).toEqual([]);
    expect(report.schemas).toBe(32);
    expect(report.examples).toBe(410);
  });

  it('mantém o mesmo envelope em todos os esquemas', () => {
    const [first, ...others] = BUS_SCHEMAS;

    for (const schema of others) {
      expect(envelopeOf(schema)).toEqual(envelopeOf(first));
    }
  });

  it('fixa o origin de cada esquema no serviço que publica', () => {
    for (const schema of BUS_SCHEMAS) {
      const origin = JSON.parse(schema.text).properties.origin.const;

      expect(PUBLISHING_SERVICES).toContain(origin);
    }
  });
});

describe('checkContracts: esquemas', () => {
  it('aceita um esquema com exemplos que se comportam como esperado', () => {
    expect(messagesOf(sources())).toEqual([]);
  });

  it('acusa a falta de esquemas', () => {
    expect(messagesOf(sources({ schemas: [], examples: [] }))).toEqual([
      'schemas: nenhum esquema encontrado',
    ]);
  });

  it('acusa o nome fora do padrão <nome>.v<n>.json', () => {
    const schemas = [
      file({ path: 'schemas/thing-happened.json', value: schemaFor() }),
    ];

    expect(messagesOf(sources({ schemas, examples: [] }))).toEqual([
      'schemas/thing-happened.json: nome fora do padrão schemas/<nome>.v<n>.json',
    ]);
  });

  it('acusa o esquema que não é JSON', () => {
    const schemas = [{ path: SCHEMA_PATH, text: '{"type":' }];

    const [message] = messagesOf(sources({ schemas }));

    expect(message).toMatch(`${SCHEMA_PATH}: JSON inválido`);
  });

  it('acusa o esquema que não é um objeto', () => {
    const schemas = [file({ path: SCHEMA_PATH, value: [schemaFor()] })];

    expect(messagesOf(sources({ schemas }))).toEqual([
      `${SCHEMA_PATH}: o esquema não é um objeto JSON`,
    ]);
  });

  it('acusa $schema, $id e o type que não batem com o nome do arquivo', () => {
    const other = schemaFor({
      message: 'other.happened.v2',
      schema: { $schema: 'http://json-schema.org/draft-07/schema#' },
    });
    const schemas = [file({ path: SCHEMA_PATH, value: other })];

    expect(messagesOf(sources({ schemas }))).toEqual([
      `${SCHEMA_PATH}: $schema precisa ser https://json-schema.org/draft/2020-12/schema`,
      `${SCHEMA_PATH}: $id precisa ser urn:process-platform:contracts:${MESSAGE}`,
      `${SCHEMA_PATH}: properties.type.const precisa ser ${MESSAGE}`,
    ]);
  });

  it('acusa o esquema sem properties.type', () => {
    const withoutType = schemaFor({ schema: { properties: { type: true } } });
    const withoutProperties = schemaFor({ schema: { properties: undefined } });

    const typeMissing = messagesOf(
      sources({ schemas: [file({ path: SCHEMA_PATH, value: withoutType })] }),
    );
    const propertiesMissing = messagesOf(
      sources({
        schemas: [file({ path: SCHEMA_PATH, value: withoutProperties })],
      }),
    );

    const expected = `${SCHEMA_PATH}: properties.type.const precisa ser ${MESSAGE}`;
    expect(typeMissing).toEqual([expected]);
    expect(propertiesMissing).toEqual([expected]);
  });

  it('acusa o esquema que o Ajv recusa no modo estrito', () => {
    const misspelled = schemaFor({ schema: { requird: ['name'] } });

    const [message] = messagesOf(
      sources({ schemas: [file({ path: SCHEMA_PATH, value: misspelled })] }),
    );

    expect(message).toMatch(`${SCHEMA_PATH}: esquema inválido`);
  });
});

describe('checkContracts: exemplos', () => {
  it('exige ao menos um exemplo válido e um inválido', () => {
    expect(messagesOf(sources({ examples: [] }))).toEqual([
      `${SCHEMA_PATH}: falta ao menos um exemplo em examples/${MESSAGE}/valid/`,
      `${SCHEMA_PATH}: falta ao menos um exemplo em examples/${MESSAGE}/invalid/`,
    ]);
  });

  it('acusa o exemplo válido que o esquema recusa, com o motivo', () => {
    const examples = [
      file({ path: VALID_PATH, value: { type: MESSAGE, name: '' } }),
      file({ path: INVALID_PATH, value: { type: MESSAGE } }),
    ];

    expect(messagesOf(sources({ examples }))).toEqual([
      `${VALID_PATH}: exemplo válido recusado: /name must NOT have fewer than 1 characters`,
    ]);
  });

  it('aponta a raiz quando o exemplo recusado falha nela', () => {
    const examples = [
      file({ path: VALID_PATH, value: { name: 'sem tipo' } }),
      file({ path: INVALID_PATH, value: { type: MESSAGE } }),
    ];

    expect(messagesOf(sources({ examples }))).toEqual([
      `${VALID_PATH}: exemplo válido recusado: (raiz) must have required property 'type'`,
    ]);
  });

  it('acusa o exemplo inválido que o esquema aceita', () => {
    const examples = [
      file({ path: VALID_PATH, value: { type: MESSAGE, name: 'ok' } }),
      file({ path: INVALID_PATH, value: { type: MESSAGE, name: 'também ok' } }),
    ];

    expect(messagesOf(sources({ examples }))).toEqual([
      `${INVALID_PATH}: exemplo inválido aceito`,
    ]);
  });

  it('acusa o exemplo que não é JSON', () => {
    const examples = [
      { path: VALID_PATH, text: 'não é JSON' },
      file({ path: INVALID_PATH, value: { type: MESSAGE } }),
    ];

    const [message] = messagesOf(sources({ examples }));

    expect(message).toMatch(`${VALID_PATH}: JSON inválido`);
  });

  it('acusa o exemplo fora de examples/<nome>/valid ou invalid', () => {
    const misplaced = `examples/${MESSAGE}/maybe/ok.json`;
    const examples = [
      ...sources().examples,
      file({ path: misplaced, value: {} }),
    ];

    expect(messagesOf(sources({ examples }))).toEqual([
      `${misplaced}: exemplo fora de examples/<nome>.v<n>/valid|invalid/`,
    ]);
  });

  it('acusa os exemplos de um esquema que não existe', () => {
    const orphan = 'examples/gone.away.v1/valid/ok.json';
    const examples = [...sources().examples, file({ path: orphan, value: {} })];

    expect(messagesOf(sources({ examples }))).toEqual([
      'examples/gone.away.v1: exemplos sem o esquema schemas/gone.away.v1.json',
    ]);
  });
});

describe('readContractSources', () => {
  it('lê os esquemas e os exemplos com o caminho relativo ao projeto', () => {
    const read = readContractSources(PROJECT_ROOT);

    expect(read.schemas.map((schema) => schema.path)).toEqual([
      'schemas/binding.activated.v1.json',
      'schemas/binding.removed.v1.json',
      'schemas/card.capacity-wait-expired.v1.json',
      'schemas/card.create-requested.v1.json',
      'schemas/card.created.v1.json',
      'schemas/card.milestone-applied.v1.json',
      'schemas/card.milestone-requested.v1.json',
      'schemas/card.moved.v1.json',
      'schemas/card.run-swap-requested.v1.json',
      'schemas/card.run-swapped.v1.json',
      'schemas/card.start-requested.v1.json',
      'schemas/integration.webhook-event.v1.json',
      'schemas/run.ad-hoc-activity-cancel-requested.v1.json',
      'schemas/run.ad-hoc-activity-requested.v1.json',
      'schemas/run.boundary-triggered.v1.json',
      'schemas/run.closed.v1.json',
      'schemas/run.decision-rejected.v1.json',
      'schemas/run.external-signal-requested.v1.json',
      'schemas/run.message-publication-requested.v1.json',
      'schemas/run.message-requested.v1.json',
      'schemas/run.message-sent.v1.json',
      'schemas/run.migrated.v1.json',
      'schemas/run.paused.v1.json',
      'schemas/run.resumed.v1.json',
      'schemas/run.signal-publication-requested.v1.json',
      'schemas/run.signal-thrown.v1.json',
      'schemas/run.start-requested.v1.json',
      'schemas/task.completion-requested.v1.json',
      'schemas/task.decided.v1.json',
      'schemas/task.dispatched.v1.json',
      'schemas/task.withdrawn.v1.json',
      'schemas/workspace.deleted.v1.json',
    ]);
    expect(read.examples[0]?.path).toBe(
      'examples/binding.activated.v1/invalid/binding-version-zero.json',
    );
  });

  it('devolve listas vazias quando as pastas não existem', () => {
    expect(readContractSources(MISSING_ROOT)).toEqual({
      schemas: [],
      examples: [],
      activities: [],
      agentProfiles: [],
    });
  });
});

describe('main', () => {
  it('resume o que conferiu e termina com 0', () => {
    const log = { info: vi.fn(), error: vi.fn() };

    const code = main({ root: PROJECT_ROOT, log });

    expect(code).toBe(0);
    expect(log.info).toHaveBeenCalledWith(
      'ok: 32 esquemas, 410 exemplos e 4 atividades conferidos; perfis de agente: 1',
    );
    expect(log.error).not.toHaveBeenCalled();
  });

  it('lista cada problema e termina com 1', () => {
    const log = { info: vi.fn(), error: vi.fn() };

    const code = main({ root: MISSING_ROOT, log });

    expect(code).toBe(1);
    expect(log.error).toHaveBeenCalledWith(
      'schemas: nenhum esquema encontrado',
    );
    expect(log.info).not.toHaveBeenCalled();
  });
});
