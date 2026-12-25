import { readCollaboration } from '../process-collaboration-reading';
import { readJsonFile } from './files';
import type { IssueBody, JsonObject, ValidationBody } from './records';
import type { ValidationAnswer } from './world';

interface NodeTypeLimits {
  readonly kind: string;
  readonly inputLimit: number | null;
  readonly outputMode: string;
}

interface Branch {
  readonly id: string;
  readonly name: string;
  readonly condition: string | undefined;
}

interface Block {
  readonly id: string;
  readonly label: string;
  readonly type: string;
  readonly role: string | undefined;
  /** Os ramos de saída do bloco, quando ele os tem (decisão e divisões). */
  readonly branches: readonly Branch[];
}

const BRANCHES_MODE = 'branches';

const NO_INPUT = 0;
const NO_OUTPUT = 'none';
const NODE_TYPES = (
  readJsonFile('node-types.json') as {
    readonly items: readonly NodeTypeLimits[];
  }
).items;

function recordOf(value: unknown): JsonObject {
  const isRecord =
    typeof value === 'object' && value !== null && !Array.isArray(value);
  return isRecord ? (value as JsonObject) : {};
}

function listOf({
  value,
  field,
}: {
  readonly value: JsonObject;
  readonly field: string;
}): readonly JsonObject[] {
  const list = value[field];
  return Array.isArray(list) ? list.map(recordOf) : [];
}

function branchesOf(data: JsonObject): readonly Branch[] {
  const list = Array.isArray(data.branches) ? data.branches : [];
  return list.map((entry) => {
    const branch = recordOf(entry);
    const id = String(branch.id);
    return {
      id,
      name: String(branch.name ?? branch.label ?? id),
      condition:
        typeof branch.condition === 'string' ? branch.condition : undefined,
    };
  });
}

function blocksOf(document: JsonObject): readonly Block[] {
  const graph = recordOf(document.graph);
  return listOf({ value: graph, field: 'nodes' }).map((node) => {
    const data = recordOf(node.data);
    const type = String(node.type);
    return {
      id: String(node.id),
      type,
      label: typeof data.label === 'string' ? data.label : type,
      role: typeof data.role === 'string' ? data.role : undefined,
      branches: branchesOf(data),
    };
  });
}

function connectedEnds(document: JsonObject): {
  readonly sources: ReadonlySet<unknown>;
  readonly targets: ReadonlySet<unknown>;
  /** As saídas ligadas, como `bloco/ramo`. */
  readonly outlets: ReadonlySet<string>;
} {
  const edges = listOf({ value: recordOf(document.graph), field: 'edges' });
  return {
    sources: new Set(edges.map((edge) => edge.source)),
    targets: new Set(edges.map((edge) => edge.target)),
    outlets: new Set(
      edges.map((edge) => `${edge.source}/${edge.sourceHandle}`),
    ),
  };
}

function issueOf(fields: Omit<IssueBody, 'severity'>): IssueBody {
  return { severity: 'error', ...fields };
}

function bodyOf(issues: readonly IssueBody[]): ValidationBody {
  return { issues, levels: [] };
}

/**
 * A validação do serviço no que a tela mostra: cada bloco que o catálogo diz ter entrada e não tem ligação chegando, e
 * cada bloco que tem saída e não tem ligação saindo, vira um erro. Não faz o resto da validação do serviço, que tem
 * teste próprio.
 */
export const missingConnections: ValidationAnswer = (document) => {
  const { sources, targets, outlets } = connectedEnds(document);
  const issues: IssueBody[] = [];
  for (const block of blocksOf(document)) {
    const type = NODE_TYPES.find((item) => item.kind === block.type);
    if (type === undefined) {
      continue;
    }
    if (type.inputLimit !== NO_INPUT && !targets.has(block.id)) {
      issues.push(
        issueOf({
          code: 'missing_input',
          nodeId: block.id,
          message: `${block.label} não tem conexão de entrada.`,
        }),
      );
    }
    if (type.outputMode === BRANCHES_MODE && block.branches.length > 0) {
      for (const branch of block.branches) {
        if (!outlets.has(`${block.id}/${branch.id}`)) {
          issues.push(
            issueOf({
              code: 'missing_output',
              nodeId: block.id,
              itemId: branch.id,
              message: `${block.label}: o ramo ${branch.name} não tem conexão de saída.`,
            }),
          );
        }
      }
    } else if (type.outputMode !== NO_OUTPUT && !sources.has(block.id)) {
      issues.push(
        issueOf({
          code: 'missing_output',
          nodeId: block.id,
          message: `${block.label} não tem conexão de saída.`,
        }),
      );
    }
  }
  return bodyOf(issues);
};

/** O aviso de cada tarefa humana sem papel responsável, como o serviço o dá. */
export const humanTasksWithoutRole: ValidationAnswer = (document) => {
  const issues = blocksOf(document)
    .filter((block) => block.type === 'human-task' && !block.role)
    .map(
      (block): IssueBody => ({
        code: 'human_task_without_role',
        severity: 'warning',
        nodeId: block.id,
        field: 'role',
        message: `${block.label} não tem papel responsável.`,
      }),
    );
  return bodyOf(issues);
};

export interface RefusedCondition {
  readonly nodeId: string;
  readonly branchId: string;
  /** A condição que o serviço recusa: quando o ramo a troca, o problema some. */
  readonly condition: string;
  /** O texto que o serviço dá ao problema. */
  readonly message: string;
}

/**
 * O erro `rule-condition` que o serviço dá à condição de um ramo, enquanto o ramo ainda a traz. Não avalia a expressão:
 * quem diz que ela é recusada, e com que texto, é o teste.
 */
export function refusedCondition(refused: RefusedCondition): ValidationAnswer {
  const { nodeId, branchId, condition, message } = refused;
  return (document) => {
    const block = blocksOf(document).find(
      (candidate) => candidate.id === nodeId,
    );
    const branch = block?.branches.find(
      (candidate) => candidate.id === branchId,
    );
    if (branch?.condition !== condition) {
      return bodyOf([]);
    }
    return bodyOf([
      issueOf({
        key: `rule-condition:${nodeId}:${branchId}`,
        code: 'rule-condition',
        nodeId,
        itemId: branchId,
        field: 'branches',
        message,
      }),
    ]);
  };
}

export interface UndeclaredLoop {
  /** A ligação que fecha o ciclo: enquanto o desenho a tiver, o problema continua. */
  readonly edgeId: string;
  /** O texto que o serviço dá ao problema. */
  readonly message: string;
}

/**
 * O erro `undeclared-loop` que o serviço prende à ligação que fecha um ciclo sem Laço, enquanto ela existe. Não procura
 * ciclos no desenho: quem diz qual ligação fecha o ciclo, e com que texto, é o teste.
 */
export function undeclaredLoop(loop: UndeclaredLoop): ValidationAnswer {
  const { edgeId, message } = loop;
  return (document) => {
    const edges = listOf({ value: recordOf(document.graph), field: 'edges' });
    if (!edges.some((edge) => edge.id === edgeId)) {
      return bodyOf([]);
    }
    return bodyOf([
      issueOf({
        key: `undeclared-loop:${edgeId}`,
        code: 'undeclared-loop',
        edgeId,
        message,
      }),
    ]);
  };
}

/**
 * Os problemas que o serviço dá à colaboração, cada um enquanto o participante ou o fluxo dele está no documento. Não
 * confere as regras da colaboração: quem diz quais problemas ela tem, e com que texto, é o teste.
 */
export function collaborationProblems(
  problems: readonly IssueBody[],
): ValidationAnswer {
  return (document) => {
    const { participants, messageFlows } = readCollaboration(document);
    const ids = new Set(
      [...participants, ...messageFlows].map((element) => element.id),
    );
    return bodyOf(problems.filter(({ itemId }) => ids.has(itemId)));
  };
}

/** A validação que junta os problemas de cada resposta, na ordem dada. */
export function combined(
  ...answers: readonly ValidationAnswer[]
): ValidationAnswer {
  return (document) =>
    bodyOf(answers.flatMap((answer) => answer(document).issues));
}
