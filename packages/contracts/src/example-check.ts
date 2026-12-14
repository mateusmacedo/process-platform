import type { ErrorObject, ValidateFunction } from 'ajv/dist/2020.js';
import {
  type ContractFile,
  type ContractProblem,
  EXAMPLES_DIR,
  parseContractFile,
} from './contract-sources.js';

type ExampleKind = 'valid' | 'invalid';

export interface Example {
  readonly file: ContractFile;
  readonly kind: ExampleKind;
}

export interface ExampleGrouping {
  readonly examples: readonly ContractFile[];
  /** Onde entra o problema de cada exemplo fora do padrão de pastas. */
  readonly problems: ContractProblem[];
}

export interface ExamplesCheck {
  readonly schema: ContractFile;
  readonly message: string;
  readonly examples: readonly Example[];
  readonly validate: ValidateFunction;
}

interface ExampleCheck {
  readonly example: Example;
  readonly validate: ValidateFunction;
}

const EXAMPLE_KINDS: readonly ExampleKind[] = ['valid', 'invalid'];
const EXAMPLE_FILE =
  /^examples\/(?<message>[^/]+)\/(?<kind>valid|invalid)\/[^/]+\.json$/;
const ROOT_POINTER = '(raiz)';

/** Os exemplos de cada mensagem, pelo nome da pasta; o exemplo fora do padrão vira problema. */
export function groupExamples(
  grouping: ExampleGrouping,
): Map<string, Example[]> {
  const grouped = new Map<string, Example[]>();
  for (const file of grouping.examples) {
    const groups = EXAMPLE_FILE.exec(file.path)?.groups;
    const message = groups?.message;
    const kind = groups?.kind;
    if (message === undefined || !isExampleKind(kind)) {
      grouping.problems.push({
        path: file.path,
        message: `exemplo fora de ${EXAMPLES_DIR}/<nome>.v<n>/valid|invalid/`,
      });
      continue;
    }
    const sameMessage = grouped.get(message) ?? [];
    sameMessage.push({ file, kind });
    grouped.set(message, sameMessage);
  }
  return grouped;
}

/** Exige ao menos um exemplo de cada tipo e confere cada um no esquema compilado. */
export function checkExamples(input: ExamplesCheck): ContractProblem[] {
  const { schema, message, examples, validate } = input;
  const problems: ContractProblem[] = [];
  for (const kind of EXAMPLE_KINDS) {
    const hasKind = examples.some((example) => example.kind === kind);
    if (!hasKind) {
      problems.push({
        path: schema.path,
        message: `falta ao menos um exemplo em ${EXAMPLES_DIR}/${message}/${kind}/`,
      });
    }
  }
  for (const example of examples) {
    const problem = checkExample({ example, validate });
    if (problem !== undefined) {
      problems.push(problem);
    }
  }
  return problems;
}

function isExampleKind(kind: string | undefined): kind is ExampleKind {
  return kind === 'valid' || kind === 'invalid';
}

function checkExample(input: ExampleCheck): ContractProblem | undefined {
  const { example, validate } = input;
  const parsed = parseContractFile(example.file);
  if (!parsed.ok) {
    return parsed.problem;
  }
  const accepted = validate(parsed.value);
  if (example.kind === 'valid' && !accepted) {
    return {
      path: example.file.path,
      message: `exemplo válido recusado: ${explain(validate.errors)}`,
    };
  }
  if (example.kind === 'invalid' && accepted) {
    return { path: example.file.path, message: 'exemplo inválido aceito' };
  }
  return undefined;
}

/** Os erros do Ajv numa linha: o ponteiro de cada um e a mensagem. */
export function explain(errors: ValidateFunction['errors']): string {
  const lines: string[] = [];
  for (const error of errors ?? []) {
    lines.push(describeError(error));
  }
  return lines.join('; ');
}

function describeError(error: ErrorObject): string {
  const where = error.instancePath === '' ? ROOT_POINTER : error.instancePath;
  return `${where} ${error.message}`;
}
