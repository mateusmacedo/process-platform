import { createHash } from 'node:crypto';
import type { Ajv2020 } from 'ajv/dist/2020.js';
import {
  type CatalogEntry,
  type CatalogReport,
  checkCatalog,
  type LocatedEntry,
} from './catalog-check.js';
import {
  AGENT_PROFILES_DIR,
  type ContractFile,
  type ContractProblem,
  parseContractFile,
} from './contract-sources.js';
import { isJsonObject, type JsonObject } from './schema-check.js';

export interface AgentProfilesCheck {
  /** O meta-esquema, os resumos e os perfis, lidos de `agent-profiles/`. */
  readonly files: readonly ContractFile[];
  readonly ajv: Ajv2020;
}

interface ReadData {
  readonly id: string;
  readonly type: string;
}

interface WrittenData {
  readonly id: string;
  readonly quotedFrom?: string;
}

/** O que a conferência lê de um perfil que o meta-esquema aceitou. */
interface AgentProfile extends CatalogEntry {
  readonly reads: readonly ReadData[];
  readonly writes: readonly WrittenData[];
}

interface PublishedCheck {
  readonly profiles: readonly ContractFile[];
  readonly digests: JsonObject;
}

export const PROFILE_META_SCHEMA_PATH = `${AGENT_PROFILES_DIR}/agent-profile.schema.json`;
export const PUBLISHED_PATH = `${AGENT_PROFILES_DIR}/published.json`;
const ENTRY_FILE =
  /^agent-profiles\/(?<name>[a-z][a-z0-9]*(?:-[a-z0-9]+)*)\.v(?<version>[1-9]\d*)\.json$/;

/**
 * Confere o catálogo de perfis de agente: além do que vale para todo catálogo,
 * cada dado tem um id só no perfil, a citação sai de um texto que o perfil lê,
 * e a versão publicada continua igual ao resumo gravado dela.
 */
export function checkAgentProfiles(check: AgentProfilesCheck): CatalogReport {
  const published = check.files.find((file) => file.path === PUBLISHED_PATH);
  const catalogFiles = check.files.filter((file) => file !== published);
  const catalog = checkCatalog<AgentProfile>({
    dir: AGENT_PROFILES_DIR,
    metaSchemaPath: PROFILE_META_SCHEMA_PATH,
    entryFile: ENTRY_FILE,
    files: catalogFiles,
    ajv: check.ajv,
    checkDetails: (located) => [
      ...checkDataIds(located),
      ...checkQuotes(located),
    ],
  });
  const profiles = catalogFiles.filter((file) => ENTRY_FILE.test(file.path));
  return {
    problems: [...catalog.problems, ...checkPublished(published, profiles)],
    entries: catalog.entries,
  };
}

/**
 * O resumo de uma versão. WHY: sai do valor, e não do texto, para a formatação
 * do arquivo não contar como mudança do perfil.
 */
export function digestOf(profile: unknown): string {
  return createHash('sha256').update(JSON.stringify(profile)).digest('hex');
}

function checkDataIds(located: LocatedEntry<AgentProfile>): ContractProblem[] {
  const { reads, writes } = located.entry;
  const seen = new Set<string>();
  const problems: ContractProblem[] = [];
  for (const { id } of [...reads, ...writes]) {
    if (seen.has(id)) {
      problems.push({
        path: located.path,
        message: `o dado ${id} aparece mais de uma vez em reads e writes`,
      });
    }
    seen.add(id);
  }
  return problems;
}

function checkQuotes(located: LocatedEntry<AgentProfile>): ContractProblem[] {
  const readTexts = new Set<string>();
  for (const data of located.entry.reads) {
    if (data.type === 'text') {
      readTexts.add(data.id);
    }
  }
  const problems: ContractProblem[] = [];
  for (const { id, quotedFrom } of located.entry.writes) {
    if (quotedFrom !== undefined && !readTexts.has(quotedFrom)) {
      problems.push({
        path: located.path,
        message: `${id} cita ${quotedFrom}, que não é um texto de reads`,
      });
    }
  }
  return problems;
}

function checkPublished(
  published: ContractFile | undefined,
  profiles: readonly ContractFile[],
): ContractProblem[] {
  if (published === undefined) {
    return [{ path: PUBLISHED_PATH, message: 'resumos das versões ausentes' }];
  }
  const parsed = parseContractFile(published);
  if (!parsed.ok) {
    return [parsed.problem];
  }
  if (!isJsonObject(parsed.value)) {
    return [{ path: PUBLISHED_PATH, message: 'não é um objeto JSON' }];
  }
  const check = { profiles, digests: parsed.value };
  return [...checkDigests(check), ...checkRemoved(check)];
}

function checkDigests(check: PublishedCheck): ContractProblem[] {
  const problems: ContractProblem[] = [];
  for (const file of check.profiles) {
    const profile = parseContractFile(file);
    if (!profile.ok) {
      continue;
    }
    const digest = digestOf(profile.value);
    const recorded = check.digests[versionOf(file)];
    if (recorded === undefined) {
      problems.push({
        path: file.path,
        message: `versão sem resumo em ${PUBLISHED_PATH}: acrescente "${versionOf(file)}": "${digest}"`,
      });
    } else if (recorded !== digest) {
      problems.push({
        path: file.path,
        message:
          'a versão publicada mudou: volte ao conteúdo dela e crie o arquivo da versão seguinte',
      });
    }
  }
  return problems;
}

function checkRemoved(check: PublishedCheck): ContractProblem[] {
  const present = new Set(check.profiles.map(versionOf));
  const problems: ContractProblem[] = [];
  for (const version of Object.keys(check.digests)) {
    if (!present.has(version)) {
      problems.push({
        path: `${AGENT_PROFILES_DIR}/${version}.json`,
        message: 'a versão publicada não está mais no catálogo',
      });
    }
  }
  return problems;
}

/** A versão pelo nome do arquivo, como `purpose-triage.v1`. */
function versionOf(file: ContractFile): string {
  return file.path.slice(AGENT_PROFILES_DIR.length + 1, -'.json'.length);
}
