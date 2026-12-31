import { join } from 'node:path';
import { describe, expect, it } from 'vitest';
import {
  checkAgentProfiles,
  digestOf,
  PROFILE_META_SCHEMA_PATH,
  PUBLISHED_PATH,
} from './agent-profile-check.js';
import { createAjv } from './check-contracts.js';
import { type ContractFile, readContractSources } from './contract-sources.js';

interface JsonFile {
  readonly path: string;
  readonly value: unknown;
}

const PROJECT_ROOT = join(import.meta.dirname, '..');
const PROJECT_FILES = readContractSources(PROJECT_ROOT).agentProfiles;
const PROFILE_PATH = 'agent-profiles/thing-reader.v1.json';

function metaSchema(): ContractFile {
  const found = PROJECT_FILES.find(
    (file) => file.path === PROFILE_META_SCHEMA_PATH,
  );
  if (found === undefined) {
    throw new Error(`o projeto não tem ${PROFILE_META_SCHEMA_PATH}`);
  }
  return found;
}

function data(overrides: Record<string, unknown>): Record<string, unknown> {
  return {
    title: 'Dado',
    description: 'Um dado do perfil.',
    type: 'text',
    ...overrides,
  };
}

function profile(
  overrides: Record<string, unknown> = {},
): Record<string, unknown> {
  return {
    name: 'thing-reader',
    version: 1,
    title: 'Leitura da coisa',
    description: 'Lê a coisa.',
    capability: 'extraction',
    objective: 'Dizer o que é a coisa.',
    instructions: ['Escreva o que é a coisa.'],
    reads: [data({ id: 'source' })],
    writes: [data({ id: 'quote', quotedFrom: 'source' })],
    actions: ['contribute'],
    returnReasons: [{ code: 'not_found', title: 'Não encontrada' }],
    ...overrides,
  };
}

function file({ path, value }: JsonFile): ContractFile {
  return { path, text: JSON.stringify(value) };
}

function published(digests: unknown): ContractFile {
  return file({ path: PUBLISHED_PATH, value: digests });
}

function withProfile(value: unknown): ContractFile[] {
  return [
    metaSchema(),
    published({ 'thing-reader.v1': digestOf(value) }),
    file({ path: PROFILE_PATH, value }),
  ];
}

function messagesOf(files: readonly ContractFile[]): string[] {
  const report = checkAgentProfiles({ files, ajv: createAjv() });
  return report.problems.map(({ path, message }) => `${path}: ${message}`);
}

describe('checkAgentProfiles: catálogo do projeto', () => {
  it('aceita a triagem de finalidade na versão 1', () => {
    const report = checkAgentProfiles({
      files: PROJECT_FILES,
      ajv: createAjv(),
    });

    expect(report).toEqual({ problems: [], entries: 1 });
    expect(PROJECT_FILES.map((found) => found.path)).toContain(
      'agent-profiles/purpose-triage.v1.json',
    );
  });
});

describe('checkAgentProfiles: perfis', () => {
  it('aceita o perfil completo', () => {
    expect(messagesOf(withProfile(profile()))).toEqual([]);
  });

  it.each([
    ['sem instruções', { instructions: [] }, '/instructions'],
    ['sem dado para ler', { reads: [] }, '/reads'],
    ['com ação desconhecida', { actions: ['approve'] }, '/actions/0'],
    ['com ação repetida', { actions: ['complete', 'complete'] }, '/actions'],
    ['com capacidade desconhecida', { capability: 'chat' }, '/capability'],
    [
      'que lê arquivo',
      { reads: [data({ id: 'source', type: 'file' })] },
      '/reads/0/type',
    ],
    [
      'com citação que não é texto',
      { writes: [data({ id: 'q', type: 'number', quotedFrom: 'source' })] },
      '/writes/0',
    ],
  ])('acusa o perfil %s', (_case, overrides, where) => {
    const [message] = messagesOf(withProfile(profile(overrides)));

    expect(message).toContain(
      `${PROFILE_PATH}: entrada recusada pelo meta-esquema: `,
    );
    expect(message).toContain(where);
  });

  it('acusa o dado repetido entre reads e writes', () => {
    const repeated = profile({ writes: [data({ id: 'source' })] });

    expect(messagesOf(withProfile(repeated))).toEqual([
      `${PROFILE_PATH}: o dado source aparece mais de uma vez em reads e writes`,
    ]);
  });

  it.each([
    ['não é lido', [data({ id: 'other' })]],
    ['não é texto', [data({ id: 'source', type: 'number' })]],
  ])('acusa a citação de um dado que %s', (_case, reads) => {
    expect(messagesOf(withProfile(profile({ reads })))).toEqual([
      `${PROFILE_PATH}: quote cita source, que não é um texto de reads`,
    ]);
  });
});

describe('checkAgentProfiles: versões publicadas', () => {
  it('acusa a versão publicada que mudou', () => {
    const files = [
      metaSchema(),
      published({ 'thing-reader.v1': digestOf(profile()) }),
      file({ path: PROFILE_PATH, value: profile({ title: 'Outro título' }) }),
    ];

    expect(messagesOf(files)).toEqual([
      `${PROFILE_PATH}: a versão publicada mudou: volte ao conteúdo dela e crie o arquivo da versão seguinte`,
    ]);
  });

  it('não conta a formatação do arquivo como mudança', () => {
    const files = [
      metaSchema(),
      published({ 'thing-reader.v1': digestOf(profile()) }),
      { path: PROFILE_PATH, text: JSON.stringify(profile(), null, 2) },
    ];

    expect(messagesOf(files)).toEqual([]);
  });

  it('acusa a versão sem resumo e mostra o que acrescentar', () => {
    const files = [
      metaSchema(),
      published({}),
      file({ path: PROFILE_PATH, value: profile() }),
    ];

    expect(messagesOf(files)).toEqual([
      `${PROFILE_PATH}: versão sem resumo em ${PUBLISHED_PATH}: acrescente "thing-reader.v1": "${digestOf(profile())}"`,
    ]);
  });

  it('acusa a versão publicada que saiu do catálogo', () => {
    const files = [
      ...withProfile(profile()).filter(({ path }) => path !== PUBLISHED_PATH),
      published({
        'thing-reader.v1': digestOf(profile()),
        'gone.v1': 'resumo',
      }),
    ];

    expect(messagesOf(files)).toEqual([
      'agent-profiles/gone.v1.json: a versão publicada não está mais no catálogo',
    ]);
  });

  it('acusa só uma vez o perfil que não é JSON', () => {
    const files = [
      metaSchema(),
      published({ 'thing-reader.v1': 'resumo' }),
      { path: PROFILE_PATH, text: '{' },
    ];

    const messages = messagesOf(files);

    expect(messages).toHaveLength(1);
    expect(messages[0]).toContain(`${PROFILE_PATH}: JSON inválido: `);
  });

  it('acusa a falta dos resumos', () => {
    const files = withProfile(profile()).filter(
      ({ path }) => path !== PUBLISHED_PATH,
    );

    expect(messagesOf(files)).toEqual([
      `${PUBLISHED_PATH}: resumos das versões ausentes`,
    ]);
  });

  it.each([
    ['não são JSON', '{', 'JSON inválido: '],
    ['não são um objeto', '[]', 'não é um objeto JSON'],
  ])('acusa os resumos que %s', (_case, text, message) => {
    const files = withProfile(profile()).map((found) =>
      found.path === PUBLISHED_PATH ? { path: PUBLISHED_PATH, text } : found,
    );

    expect(messagesOf(files)[0]).toContain(`${PUBLISHED_PATH}: ${message}`);
  });
});
