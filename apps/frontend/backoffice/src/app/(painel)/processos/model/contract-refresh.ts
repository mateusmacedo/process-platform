/** A reimportação: o arquivo novo passa a valer nas operações marcadas, e os ids das que já existiam ficam. */
import {
  type ImportedOperation,
  importedOperations,
  proposalOperation,
} from './contract-compare';
import type { ContractParams } from './contract-edits';
import { fileNames, keepingNotes, upsert } from './contract-merge';
import type { Declarations } from './declarations';
import type { OperationDeclaration } from './interfaces';
import { proposalIds, renameProposal } from './proposal-ids';
import {
  type ContractSource,
  findContract,
  type ServiceBinding,
} from './service-contracts';

/** A marca da operação que o arquivo novo não tem mais, em `extensionElements`. */
export const MISSING_MARK = 'missingFromContract';

export function isMissingFromContract({
  extensionElements,
}: OperationDeclaration): boolean {
  return extensionElements?.[MISSING_MARK] === true;
}

interface MarkingParams {
  readonly operation: OperationDeclaration;
  readonly missing: boolean;
}

function marked({ operation, missing }: MarkingParams): OperationDeclaration {
  const { [MISSING_MARK]: _previous, ...others } =
    operation.extensionElements ?? {};
  const next = missing ? { ...others, [MISSING_MARK]: true } : others;
  const { extensionElements: _old, ...rest } = operation;
  return Object.keys(next).length === 0
    ? rest
    : { ...rest, extensionElements: next };
}

function faultKey(fault: object): string {
  const { errorRef: _ref, ...where } = fault as { errorRef: string };
  return JSON.stringify(where);
}

function faultsOf(binding: ServiceBinding) {
  return binding.transport === 'http'
    ? binding.http.faults
    : binding.soap.faults;
}

interface PairParams {
  readonly declarations: Declarations;
  readonly proposal: Declarations;
  readonly proposed: ImportedOperation;
  readonly current: ImportedOperation;
}

/** Os ids da proposta que passam a ser os que o processo já usava na mesma operação. */
function keptIds({
  declarations,
  proposal,
  proposed,
  current,
}: PairParams): readonly (readonly [string, string])[] {
  const pairs: [string | undefined, string | undefined][] = [
    [proposed.operation.id, current.operation.id],
    [proposed.binding.id, current.binding.id],
  ];
  const itemOf = (from: Declarations, messageRef: string | undefined) =>
    from.messages.find(({ id }) => id === messageRef)?.itemRef;
  for (const side of ['inMessageRef', 'outMessageRef'] as const) {
    const before = current.operation[side];
    const after = proposed.operation[side];
    pairs.push(
      [after, before],
      [itemOf(proposal, after), itemOf(declarations, before)],
    );
  }
  const known = new Map(
    faultsOf(current.binding).map((f) => [faultKey(f), f.errorRef]),
  );
  const structureOf = (from: Declarations, errorId: string | undefined) =>
    from.errors.find(({ id }) => id === errorId)?.structureRef;
  for (const fault of faultsOf(proposed.binding)) {
    const before = known.get(faultKey(fault));
    pairs.push(
      [fault.errorRef, before],
      [
        structureOf(proposal, fault.errorRef),
        structureOf(declarations, before),
      ],
    );
  }
  return pairs.filter(
    (pair): pair is [string, string] => Boolean(pair[0]) && Boolean(pair[1]),
  );
}

export interface RefreshParams extends ContractParams {
  /** A proposta das operações marcadas; vazia quando nada foi marcado. */
  readonly proposal: Declarations;
  readonly source: ContractSource;
  /** As chaves de tudo o que o arquivo novo tem. */
  readonly listed: readonly string[];
  readonly marked: ReadonlySet<string>;
  /** A chave nova ligada à antiga, na operação que o serviço renomeou. */
  readonly links: ReadonlyMap<string, string>;
  readonly createId: () => string;
}

interface Renaming {
  readonly ids: ReadonlyMap<string, string>;
  /** As chaves antigas que a proposta substitui. */
  readonly replaced: ReadonlySet<string>;
}

function renaming(params: RefreshParams): Renaming {
  const { declarations, proposal, links, createId, contractId } = params;
  const current = importedOperations(params);
  const contract = findContract({ declarations, id: contractId });
  const [offered] = proposal.serviceContracts;
  const ids = new Map(proposalIds(proposal).map((id) => [id, createId()]));
  const replaced = new Set<string>();
  if (contract && offered) {
    ids.set(offered.id, contract.id);
    ids.set(offered.endPointRef, contract.endPointRef);
  }
  for (const sourceKey of params.marked) {
    const proposed = proposalOperation({ proposal, sourceKey });
    const oldKey = links.get(sourceKey) ?? sourceKey;
    const before = current.get(oldKey);
    if (proposed && before) {
      replaced.add(oldKey);
      for (const [from, to] of keptIds({
        declarations,
        proposal,
        proposed,
        current: before,
      })) {
        ids.set(from, to);
      }
    }
  }
  return { ids, replaced };
}

interface OperationsParams {
  readonly params: RefreshParams;
  readonly incoming: readonly OperationDeclaration[];
  readonly replaced: ReadonlySet<string>;
}

/** As interfaces do contrato com as operações do arquivo, marcando as que ele não tem mais. */
function refreshedInterfaces({
  params,
  incoming,
  replaced,
}: OperationsParams): Declarations['interfaces'] {
  const { declarations, contractId, listed } = params;
  const inFile = new Set(listed);
  const current = importedOperations(params);
  const keyOf = new Map(
    [...current].map(([key, { operation }]) => [operation.id, key]),
  );
  const unknown = incoming.filter(({ id }) => !keyOf.has(id));
  const receiver = declarations.interfaces.find(
    ({ implementationRef }) => implementationRef === contractId,
  )?.id;
  return declarations.interfaces.map((declared) => {
    if (declared.implementationRef !== contractId) {
      return declared;
    }
    const arriving = fileNames({
      current: declared.operations,
      incoming: [
        ...declared.operations.flatMap(
          ({ id }) => incoming.find((next) => next.id === id) ?? [],
        ),
        ...(declared.id === receiver ? unknown : []),
      ],
    });
    const kept = declared.operations.map((operation) => {
      const next = arriving.find(({ id }) => id === operation.id);
      const key = keyOf.get(operation.id);
      if (next !== undefined) {
        const updated = keepingNotes({ before: operation, after: next });
        return marked({ operation: updated, missing: false });
      }
      return key === undefined
        ? operation
        : marked({
            operation,
            missing: !inFile.has(key) && !replaced.has(key),
          });
    });
    const fresh = arriving.filter(({ id }) => !keyOf.has(id));
    return { ...declared, operations: [...kept, ...fresh] };
  });
}

export function refreshContract(params: RefreshParams): Declarations {
  const { declarations, contractId } = params;
  const { ids, replaced } = renaming(params);
  const next = renameProposal({ proposal: params.proposal, ids });
  const [offered] = next.serviceContracts;
  return {
    ...declarations,
    itemDefinitions: upsert({
      current: declarations.itemDefinitions,
      incoming: next.itemDefinitions,
      merge: (before, after) => keepingNotes({ before, after }),
    }),
    messages: upsert({
      current: declarations.messages,
      incoming: fileNames({
        current: declarations.messages,
        incoming: next.messages,
      }),
      merge: (before, after) => ({
        ...keepingNotes({ before, after }),
        ...(before.retention && { retention: before.retention }),
      }),
    }),
    errors: upsert({
      current: declarations.errors,
      incoming: fileNames({
        current: declarations.errors,
        incoming: next.errors,
      }),
      merge: (before, after) => keepingNotes({ before, after }),
    }),
    interfaces: refreshedInterfaces({
      params,
      replaced,
      incoming: next.interfaces.flatMap(({ operations }) => operations),
    }),
    serviceContracts: declarations.serviceContracts.map((contract) =>
      contract.id === contractId
        ? {
            ...contract,
            source: params.source,
            bindings: upsert({
              current: contract.bindings,
              incoming: offered?.bindings ?? [],
            }),
          }
        : contract,
    ),
  };
}
