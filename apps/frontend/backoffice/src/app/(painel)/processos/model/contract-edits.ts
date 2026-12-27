/** Edição das definições com um contrato importado: aplicar a proposta, trocar a conexão e remover. */
import type { Graph, GraphEdge, GraphNode } from './blocks';
import {
  declarationUsage,
  itemUsage,
  type UsageParams,
} from './declaration-edits';
import type { Declarations } from './declarations';
import { operationUsage } from './interface-usage';
import type { InterfaceDeclaration } from './interfaces';
import { proposalIds, renameProposal } from './proposal-ids';
import { findContract, findEndPoint } from './service-contracts';

interface FreeNameParams {
  readonly name: string;
  readonly taken: Set<string>;
}

/** O nome do arquivo ou, se já houver um igual, ele com um número no fim; o escolhido passa a estar em uso. */
export function claimName({ name, taken }: FreeNameParams): string {
  let candidate = name;
  let count = 2;
  while (taken.has(candidate)) {
    candidate = `${name} ${count}`;
    count += 1;
  }
  taken.add(candidate);
  return candidate;
}

interface OptionallyNamed {
  readonly name?: string;
}

function namesOf(list: readonly OptionallyNamed[]): Set<string> {
  return new Set(list.map(({ name }) => name ?? ''));
}

export interface ImportParams {
  readonly declarations: Declarations;
  readonly proposal: Declarations;
  readonly createId: () => string;
  readonly connectionId?: string;
  /** O nome da mensagem do exemplo de JSON, que a pessoa escreveu. */
  readonly messageName?: string;
}

/** Junta a proposta às definições, com ids do painel e sem repetir nome. */
export function importContract({
  declarations,
  proposal,
  createId,
  connectionId,
  messageName,
}: ImportParams): Declarations {
  const ids = new Map(proposalIds(proposal).map((id) => [id, createId()]));
  const next = renameProposal({ proposal, ids });
  const messageNames = namesOf(declarations.messages);
  const errorNames = namesOf(declarations.errors);
  const interfaceNames = namesOf(declarations.interfaces);
  const contractNames = namesOf(declarations.serviceContracts);
  const serviceContracts = next.serviceContracts.map((contract) => ({
    ...contract,
    name: claimName({ name: contract.name, taken: contractNames }),
  }));
  const endPoints = next.endPoints.map((endPoint) => {
    const owner = serviceContracts.find(
      ({ endPointRef }) => endPointRef === endPoint.id,
    );
    return {
      ...endPoint,
      name: endPoint.name ?? owner?.name,
      ...(connectionId && { connectionId }),
    };
  });
  return {
    ...declarations,
    itemDefinitions: [...declarations.itemDefinitions, ...next.itemDefinitions],
    messages: [
      ...declarations.messages,
      ...next.messages.map((message) => ({
        ...message,
        name: claimName({
          name: messageName?.trim() || message.name,
          taken: messageNames,
        }),
      })),
    ],
    errors: [
      ...declarations.errors,
      ...next.errors.map((error) => ({
        ...error,
        name: claimName({ name: error.name, taken: errorNames }),
      })),
    ],
    interfaces: [
      ...declarations.interfaces,
      ...next.interfaces.map((declared) => ({
        ...declared,
        name: claimName({ name: declared.name, taken: interfaceNames }),
      })),
    ],
    endPoints: [...declarations.endPoints, ...endPoints],
    serviceContracts: [...declarations.serviceContracts, ...serviceContracts],
  };
}

export interface ContractParams {
  readonly declarations: Declarations;
  readonly contractId: string;
}

/** As interfaces que o contrato descreve. */
export function contractInterfaces({
  declarations,
  contractId,
}: ContractParams): readonly InterfaceDeclaration[] {
  return declarations.interfaces.filter(
    ({ implementationRef }) => implementationRef === contractId,
  );
}

export interface ConnectParams extends ContractParams {
  readonly connectionId: string | undefined;
}

/** A conexão do serviço: a do ponto de acesso do contrato. */
export function connectContract({
  declarations,
  contractId,
  connectionId,
}: ConnectParams): Declarations {
  const contract = findContract({ declarations, id: contractId });
  return {
    ...declarations,
    endPoints: declarations.endPoints.map((endPoint) => {
      if (endPoint.id !== contract?.endPointRef) {
        return endPoint;
      }
      const { connectionId: _previous, ...rest } = endPoint;
      return { ...rest, ...(connectionId && { connectionId }) };
    }),
  };
}

export function contractConnection({
  declarations,
  contractId,
}: ContractParams): string | undefined {
  const contract = findContract({ declarations, id: contractId });
  return (
    contract &&
    findEndPoint({ declarations, id: contract.endPointRef })?.connectionId
  );
}

export interface ReconnectParams<N extends GraphNode, E extends GraphEdge>
  extends ContractParams {
  readonly graph: Graph<N, E>;
  readonly from: string | undefined;
  readonly to: string | undefined;
}

/** Os blocos que chamam uma operação do contrato e ainda usavam a conexão antiga passam à nova. */
export function reconnectBlocks<N extends GraphNode, E extends GraphEdge>(
  params: ReconnectParams<N, E>,
): Graph<N, E> {
  const { graph, declarations, contractId, from, to } = params;
  const operations = new Set<string | undefined>(
    contractInterfaces({ declarations, contractId }).flatMap(
      ({ operations: declared }) => declared.map(({ id }) => id),
    ),
  );
  const nodes = graph.nodes.map((node) => {
    const { process, operationRef, connectionId } = node.data;
    if (process !== undefined) {
      const inner = reconnectBlocks({ ...params, graph: process });
      return { ...node, data: { ...node.data, process: inner } };
    }
    return operations.has(operationRef) && connectionId === from
      ? { ...node, data: { ...node.data, connectionId: to } }
      : node;
  });
  return { nodes: nodes as readonly N[], edges: graph.edges };
}

/** Onde as operações do contrato são escolhidas; com alguma, ele não sai. */
export function contractUsage({
  graph,
  declarations,
  contractId,
}: UsageParams & ContractParams): readonly string[] {
  const operationIds = contractInterfaces({
    declarations,
    contractId,
  }).flatMap(({ operations }) => operations.map(({ id }) => id));
  return operationUsage({ graph, declarations, operationIds });
}

/** Tira do que sobrou as mensagens, os erros e os itens que só o contrato removido usava. */
interface OrphanParams extends UsageParams {
  readonly removed: readonly InterfaceDeclaration[];
}

function withoutOrphans(params: OrphanParams): Declarations {
  const { graph, declarations, removed } = params;
  const operations = removed.flatMap((declared) => declared.operations);
  const messageRefs = new Set(
    operations.flatMap(({ inMessageRef, outMessageRef }) => [
      inMessageRef,
      outMessageRef,
    ]),
  );
  const errorRefs = new Set(operations.flatMap(({ errorRefs: refs }) => refs));
  const unused = (type: 'message' | 'error', id: string) =>
    declarationUsage({ graph, declarations, type, id }).length === 0;
  const messages = declarations.messages.filter(
    ({ id }) => !(messageRefs.has(id) && unused('message', id)),
  );
  const errors = declarations.errors.filter(
    ({ id }) => !(errorRefs.has(id) && unused('error', id)),
  );
  const kept = { ...declarations, messages, errors };
  const itemRefs = new Set([
    ...declarations.messages.map(({ itemRef }) => itemRef),
    ...declarations.errors.map(({ structureRef }) => structureRef),
  ]);
  const itemDefinitions = declarations.itemDefinitions.filter(
    ({ id }) =>
      !itemRefs.has(id) ||
      itemUsage({ graph, declarations: kept, itemId: id }).length > 0,
  );
  return { ...kept, itemDefinitions };
}

/** Tira o contrato, as interfaces dele e o que só elas usavam. */
export function removeContract({
  graph,
  declarations,
  contractId,
}: UsageParams & ContractParams): Declarations {
  const removed = contractInterfaces({ declarations, contractId });
  const gone = new Set(removed.map(({ id }) => id));
  const contract = findContract({ declarations, id: contractId });
  const serviceContracts = declarations.serviceContracts.filter(
    ({ id }) => id !== contractId,
  );
  const stillUsed = new Set(
    serviceContracts.map(({ endPointRef }) => endPointRef),
  );
  return withoutOrphans({
    graph,
    removed,
    declarations: {
      ...declarations,
      serviceContracts,
      endPoints: declarations.endPoints.filter(
        ({ id }) => id !== contract?.endPointRef || stillUsed.has(id),
      ),
      interfaces: declarations.interfaces.filter(({ id }) => !gone.has(id)),
      supportedInterfaceRefs: declarations.supportedInterfaceRefs.filter(
        (ref) => !gone.has(ref),
      ),
    },
  });
}
