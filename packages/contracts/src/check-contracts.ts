import { join } from 'node:path';
import { Ajv2020 } from 'ajv/dist/2020.js';
import { checkActivities } from './activity-check.js';
import { checkAgentProfiles } from './agent-profile-check.js';
import {
  type ContractProblem,
  type ContractSources,
  EXAMPLES_DIR,
  readContractSources,
  SCHEMAS_DIR,
} from './contract-sources.js';
import { groupExamples } from './example-check.js';
import { checkSchema } from './schema-check.js';

export interface CheckReport {
  readonly problems: readonly ContractProblem[];
  readonly schemas: number;
  readonly examples: number;
  readonly activities: number;
  readonly agentProfiles: number;
}

export interface CheckLog {
  readonly info: (line: string) => void;
  readonly error: (line: string) => void;
}

export interface MainOptions {
  readonly root: string;
  readonly log: CheckLog;
}

const SCHEMA_FILE =
  /^schemas\/(?<message>[a-z][a-z0-9-]*(?:\.[a-z][a-z0-9-]*)+\.v[1-9]\d*)\.json$/;

// NOTE: `format` só anota, como no validador do Java; quem confere o formato é
// o `pattern` de cada campo, que os dois validadores aplicam do mesmo jeito.
export function createAjv(): Ajv2020 {
  return new Ajv2020({ strict: true, allErrors: true, validateFormats: false });
}

export function checkContracts(sources: ContractSources): CheckReport {
  const problems: ContractProblem[] = [];
  const ajv = createAjv();
  const examplesByMessage = groupExamples({
    examples: sources.examples,
    problems,
  });
  const messages = new Set<string>();
  if (sources.schemas.length === 0) {
    problems.push({ path: SCHEMAS_DIR, message: 'nenhum esquema encontrado' });
  }
  for (const file of sources.schemas) {
    const message = SCHEMA_FILE.exec(file.path)?.groups?.message;
    if (message === undefined) {
      problems.push({
        path: file.path,
        message: 'nome fora do padrão schemas/<nome>.v<n>.json',
      });
      continue;
    }
    messages.add(message);
    const examples = examplesByMessage.get(message) ?? [];
    problems.push(...checkSchema({ file, message, examples, ajv }));
  }
  for (const message of examplesByMessage.keys()) {
    if (!messages.has(message)) {
      problems.push({
        path: `${EXAMPLES_DIR}/${message}`,
        message: `exemplos sem o esquema ${SCHEMAS_DIR}/${message}.json`,
      });
    }
  }
  const activities = checkActivities({ files: sources.activities, ajv });
  problems.push(...activities.problems);
  const agentProfiles = checkAgentProfiles({
    files: sources.agentProfiles,
    ajv,
  });
  problems.push(...agentProfiles.problems);
  return {
    problems,
    schemas: sources.schemas.length,
    examples: sources.examples.length,
    activities: activities.entries,
    agentProfiles: agentProfiles.entries,
  };
}

export function main(options: MainOptions): number {
  const report = checkContracts(readContractSources(options.root));
  for (const problem of report.problems) {
    options.log.error(`${problem.path}: ${problem.message}`);
  }
  if (report.problems.length > 0) {
    return 1;
  }
  options.log.info(
    `ok: ${report.schemas} esquemas, ${report.examples} exemplos e ${report.activities} atividades conferidos; perfis de agente: ${report.agentProfiles}`,
  );
  return 0;
}

if (import.meta.main) {
  process.exitCode = main({
    root: join(import.meta.dirname, '..'),
    log: console,
  });
}
