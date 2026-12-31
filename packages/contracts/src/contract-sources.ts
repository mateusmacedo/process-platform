import { existsSync, readdirSync, readFileSync } from 'node:fs';
import { join, relative, sep } from 'node:path';

export interface ContractFile {
  readonly path: string;
  readonly text: string;
}

export interface ContractSources {
  readonly schemas: readonly ContractFile[];
  readonly examples: readonly ContractFile[];
  /** O meta-esquema e as entradas do catálogo de atividades. */
  readonly activities: readonly ContractFile[];
  /** O meta-esquema, os resumos e as entradas do catálogo de perfis de agente. */
  readonly agentProfiles: readonly ContractFile[];
}

export interface ContractProblem {
  readonly path: string;
  readonly message: string;
}

export interface Refusal {
  readonly ok: false;
  readonly problem: ContractProblem;
}

interface ParsedJson {
  readonly ok: true;
  readonly value: unknown;
}

interface JsonLocation {
  readonly root: string;
  readonly dir: string;
}

export const SCHEMAS_DIR = 'schemas';
export const EXAMPLES_DIR = 'examples';
export const ACTIVITIES_DIR = 'activities';
export const AGENT_PROFILES_DIR = 'agent-profiles';

export function readContractSources(root: string): ContractSources {
  return {
    schemas: readJsonFiles({ root, dir: SCHEMAS_DIR }),
    examples: readJsonFiles({ root, dir: EXAMPLES_DIR }),
    activities: readJsonFiles({ root, dir: ACTIVITIES_DIR }),
    agentProfiles: readJsonFiles({ root, dir: AGENT_PROFILES_DIR }),
  };
}

/** O valor JSON do arquivo, ou o problema que aponta o arquivo que não é JSON. */
export function parseContractFile(file: ContractFile): ParsedJson | Refusal {
  try {
    return { ok: true, value: JSON.parse(file.text) };
  } catch (error) {
    return {
      ok: false,
      problem: {
        path: file.path,
        message: `JSON inválido: ${reasonOf(error)}`,
      },
    };
  }
}

export function reasonOf(error: unknown): string {
  if (error instanceof Error) {
    return error.message;
  }
  return String(error);
}

function readJsonFiles(location: JsonLocation): ContractFile[] {
  const base = join(location.root, location.dir);
  if (!existsSync(base)) {
    return [];
  }
  const files: ContractFile[] = [];
  const entries = readdirSync(base, { recursive: true, withFileTypes: true });
  for (const entry of entries) {
    if (!entry.isFile()) {
      continue;
    }
    const absolute = join(entry.parentPath, entry.name);
    const path = relative(location.root, absolute).split(sep).join('/');
    files.push({ path, text: readFileSync(absolute, 'utf8') });
  }
  files.sort((left, right) => left.path.localeCompare(right.path));
  return files;
}
