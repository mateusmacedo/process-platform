import { join } from 'node:path';
import { describe, expect, it } from 'vitest';
import { checkActivities, META_SCHEMA_PATH } from './activity-check.js';
import { createAjv } from './check-contracts.js';
import { type ContractFile, readContractSources } from './contract-sources.js';

interface FieldsOverrides {
  readonly properties: Record<string, unknown>;
  readonly required: readonly string[];
}

interface EntryFile {
  readonly path: string;
  readonly value: unknown;
}

const PROJECT_ROOT = join(import.meta.dirname, '..');
const PROJECT_FILES = readContractSources(PROJECT_ROOT).activities;
const DRAFT_2020_12 = 'https://json-schema.org/draft/2020-12/schema';
const ENTRY_PATH = 'activities/thing.do.v1.json';

function metaSchema(): ContractFile {
  const found = PROJECT_FILES.find((file) => file.path === META_SCHEMA_PATH);
  if (found === undefined) {
    throw new Error(`o projeto não tem ${META_SCHEMA_PATH}`);
  }
  return found;
}

function fields(overrides: FieldsOverrides): Record<string, unknown> {
  return {
    $schema: DRAFT_2020_12,
    type: 'object',
    additionalProperties: false,
    properties: overrides.properties,
    required: overrides.required,
  };
}

function entry(
  overrides: Record<string, unknown> = {},
): Record<string, unknown> {
  return {
    name: 'thing.do',
    version: 1,
    title: 'Fazer a coisa',
    description: 'Faz a coisa no destino da conexão.',
    category: 'request',
    connectionType: 'http',
    profile: 'standard',
    safeToRepeat: false,
    timeoutSeconds: 30,
    heartbeatSeconds: 10,
    retry: {
      initialIntervalSeconds: 1,
      backoffCoefficient: 2,
      maximumIntervalSeconds: 60,
      maximumAttempts: 5,
    },
    failureCodes: ['thing_refused'],
    input: fields({
      properties: { target: { type: 'string', title: 'Alvo' } },
      required: ['target'],
    }),
    output: fields({
      properties: { done: { type: 'boolean', title: 'Feito' } },
      required: [],
    }),
    ...overrides,
  };
}

function file({ path, value }: EntryFile): ContractFile {
  return { path, text: JSON.stringify(value) };
}

function messagesOf(files: readonly ContractFile[]): string[] {
  const report = checkActivities({ files, ajv: createAjv() });
  const messages: string[] = [];
  for (const problem of report.problems) {
    messages.push(`${problem.path}: ${problem.message}`);
  }
  return messages;
}

function withEntry(value: unknown): ContractFile[] {
  return [metaSchema(), file({ path: ENTRY_PATH, value })];
}

describe('checkActivities: catálogo do projeto', () => {
  it('aceita o meta-esquema e uma entrada por versão de atividade', () => {
    const report = checkActivities({ files: PROJECT_FILES, ajv: createAjv() });

    expect(report.problems).toEqual([]);
    expect(report.entries).toBe(4);
    expect(PROJECT_FILES.map((found) => found.path)).toEqual([
      'activities/activity-type.schema.json',
      'activities/email.send.v1.json',
      'activities/http.operation.v1.json',
      'activities/http.request.v1.json',
      'activities/soap.call.v1.json',
    ]);
  });
});

describe('checkActivities: entradas', () => {
  it('aceita a versão nova como entrada nova, ao lado da anterior', () => {
    const files = [
      metaSchema(),
      file({ path: ENTRY_PATH, value: entry() }),
      file({
        path: 'activities/thing.do.v2.json',
        value: entry({ version: 2, safeToRepeat: true }),
      }),
    ];

    const report = checkActivities({ files, ajv: createAjv() });

    expect(report.problems).toEqual([]);
    expect(report.entries).toBe(2);
  });

  it('acusa a falta do meta-esquema', () => {
    expect(messagesOf([file({ path: ENTRY_PATH, value: entry() })])).toEqual([
      'activities/activity-type.schema.json: meta-esquema ausente',
    ]);
  });

  it('acusa o meta-esquema que não é JSON', () => {
    expect(messagesOf([{ path: META_SCHEMA_PATH, text: '{' }])[0]).toMatch(
      /^activities\/activity-type\.schema\.json: JSON inválido: /,
    );
  });

  it('acusa o meta-esquema que não é um objeto', () => {
    expect(messagesOf([{ path: META_SCHEMA_PATH, text: '[]' }])).toEqual([
      'activities/activity-type.schema.json: o meta-esquema não é um objeto JSON',
    ]);
  });

  it('acusa o catálogo sem entradas', () => {
    expect(messagesOf([metaSchema()])).toEqual([
      'activities: nenhuma entrada do catálogo encontrada',
    ]);
  });

  it('acusa o nome de arquivo fora do padrão <nome>.v<n>.json', () => {
    const files = [
      metaSchema(),
      file({ path: 'activities/thing.json', value: entry() }),
    ];

    expect(messagesOf(files)).toEqual([
      'activities/thing.json: nome fora do padrão activities/<nome>.v<n>.json',
    ]);
  });

  it('acusa a entrada que não é JSON', () => {
    const files = [metaSchema(), { path: ENTRY_PATH, text: '{' }];

    expect(messagesOf(files)[0]).toMatch(
      /^activities\/thing\.do\.v1\.json: JSON inválido: /,
    );
  });

  it('acusa name e version diferentes do nome do arquivo', () => {
    expect(messagesOf(withEntry(entry({ version: 2 })))).toEqual([
      'activities/thing.do.v1.json: name e version precisam ser thing.do e 1, como o nome do arquivo',
    ]);
  });

  it('acusa a entrada que o meta-esquema recusa, com o motivo', () => {
    expect(messagesOf(withEntry(entry({ category: 'other' })))[0]).toMatch(
      /^activities\/thing\.do\.v1\.json: entrada recusada pelo meta-esquema: \/category /,
    );
  });

  it.each([
    ['sem código de falha', []],
    ['com o código de falha repetido', ['thing_refused', 'thing_refused']],
    ['com o código de falha fora do formato', ['Thing Refused']],
  ])('acusa a entrada %s', (_case, failureCodes) => {
    expect(messagesOf(withEntry(entry({ failureCodes })))[0]).toMatch(
      /entrada recusada pelo meta-esquema: \/failureCodes/,
    );
  });

  it('acusa o campo fora do recorte do ADR 0035', () => {
    const outside = entry({
      input: fields({
        properties: { items: { type: 'array', title: 'Itens' } },
        required: [],
      }),
    });

    expect(messagesOf(withEntry(outside))[0]).toMatch(
      /entrada recusada pelo meta-esquema: \/input\/properties\/items/,
    );
  });

  it('acusa o heartbeat que não é menor que o prazo', () => {
    const slow = entry({ heartbeatSeconds: 30, timeoutSeconds: 30 });

    expect(messagesOf(withEntry(slow))).toEqual([
      'activities/thing.do.v1.json: heartbeatSeconds precisa ser menor que timeoutSeconds',
    ]);
  });

  it('acusa o esquema de entrada que o Ajv recusa no modo estrito', () => {
    const unknownRequired = entry({
      input: fields({
        properties: { target: { type: 'string', title: 'Alvo' } },
        required: ['missing'],
      }),
    });

    expect(messagesOf(withEntry(unknownRequired))[0]).toMatch(
      /^activities\/thing\.do\.v1\.json: input: esquema inválido: /,
    );
  });
});
