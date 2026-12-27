/** O que mudou entre um contrato do processo e o arquivo novo, operação por operação, casadas pela chave de origem. */
import { type ContractParams, contractInterfaces } from './contract-edits';
import type { Declarations } from './declarations';
import type { OperationDeclaration } from './interfaces';
import {
  findBinding,
  findContract,
  type ServiceBinding,
} from './service-contracts';

/** A operação que o processo tem e o vínculo dela com o arquivo. */
export interface ImportedOperation {
  readonly operation: OperationDeclaration;
  readonly binding: ServiceBinding;
}

/** As operações do contrato pela chave de origem. */
export function importedOperations({
  declarations,
  contractId,
}: ContractParams): ReadonlyMap<string, ImportedOperation> {
  const contract = findContract({ declarations, id: contractId });
  const found = new Map<string, ImportedOperation>();
  for (const declared of contractInterfaces({ declarations, contractId })) {
    for (const operation of declared.operations) {
      const binding = contract?.bindings.find(
        ({ id }) => id === operation.implementationRef,
      );
      if (binding !== undefined) {
        found.set(binding.sourceKey, { operation, binding });
      }
    }
  }
  return found;
}

interface StructureTextParams {
  readonly declarations: Declarations;
  readonly messageRef: string | undefined;
}

function structureText({
  declarations,
  messageRef,
}: StructureTextParams): string {
  const itemRef = declarations.messages.find(
    ({ id }) => id === messageRef,
  )?.itemRef;
  const item = declarations.itemDefinitions.find(({ id }) => id === itemRef);
  return JSON.stringify([item?.collection === true, item?.structure ?? null]);
}

function callText(binding: ServiceBinding): string {
  const block = binding.transport === 'http' ? binding.http : binding.soap;
  const faults = block.faults.map(({ errorRef: _ref, ...fault }) => fault);
  return JSON.stringify([binding.transport, { ...block, faults }]);
}

interface ErrorsTextParams {
  readonly declarations: Declarations;
  readonly operation: OperationDeclaration;
}

function errorsText({ declarations, operation }: ErrorsTextParams): string {
  const codes = operation.errorRefs.map(
    (ref) => declarations.errors.find(({ id }) => id === ref)?.errorCode ?? '',
  );
  return JSON.stringify(codes.toSorted((a, b) => a.localeCompare(b)));
}

type Aspects = Readonly<Record<string, string>>;

interface AspectsParams {
  readonly declarations: Declarations;
  readonly imported: ImportedOperation;
}

function aspects({ declarations, imported }: AspectsParams): Aspects {
  const { operation, binding } = imported;
  return {
    nome: operation.name,
    chamada: callText(binding),
    'campos da entrada': structureText({
      declarations,
      messageRef: operation.inMessageRef,
    }),
    'campos da resposta': structureText({
      declarations,
      messageRef: operation.outMessageRef,
    }),
    erros: errorsText({ declarations, operation }),
  };
}

export interface ComparedOperation {
  readonly sourceKey: string;
  readonly name: string;
  /** O que mudou; vazio na operação igual. */
  readonly changes: readonly string[];
}

export interface KeyedOperation {
  readonly sourceKey: string;
  readonly name: string;
}

export interface ContractComparison {
  readonly equal: readonly ComparedOperation[];
  readonly changed: readonly ComparedOperation[];
  readonly added: readonly KeyedOperation[];
  readonly gone: readonly KeyedOperation[];
  /** As que o processo tem e o arquivo novo traz de um jeito que não dá para importar. */
  readonly refused: readonly RefusedOperation[];
}

export interface RefusedOperation extends KeyedOperation {
  readonly refusal: string;
}

export interface FileOperation extends KeyedOperation {
  readonly refusal: string | null;
}

export interface CompareParams extends ContractParams {
  /** As propostas das operações do arquivo que o contrato já tem, em levas do tamanho que a rota aceita. */
  readonly proposals: readonly Declarations[];
  /** Tudo o que o arquivo novo tem. */
  readonly listed: readonly FileOperation[];
}

export function compareContract(params: CompareParams): ContractComparison {
  const { declarations, proposals, listed } = params;
  const current = importedOperations(params);
  const inFile = new Map(listed.map((item) => [item.sourceKey, item]));
  const refused: RefusedOperation[] = [];
  const compared: ComparedOperation[] = [];
  const gone: KeyedOperation[] = [];
  for (const [sourceKey, imported] of current) {
    const { name } = imported.operation;
    const file = inFile.get(sourceKey);
    if (file === undefined) {
      gone.push({ sourceKey, name });
      continue;
    }
    if (file.refusal !== null) {
      refused.push({ sourceKey, name, refusal: file.refusal });
      continue;
    }
    const proposal = proposals.find((candidate) =>
      proposalOperation({ proposal: candidate, sourceKey }),
    );
    const proposed = proposal && proposalOperation({ proposal, sourceKey });
    if (proposal === undefined || proposed === undefined) {
      continue;
    }
    const before = aspects({ declarations, imported });
    const after = aspects({ declarations: proposal, imported: proposed });
    const changes = Object.keys(before).filter(
      (aspect) => before[aspect] !== after[aspect],
    );
    compared.push({ sourceKey, name, changes });
  }
  return {
    equal: compared.filter(({ changes }) => changes.length === 0),
    changed: compared.filter(({ changes }) => changes.length > 0),
    added: listed
      .filter(
        ({ sourceKey, refusal }) => refusal === null && !current.has(sourceKey),
      )
      .map(({ sourceKey, name }) => ({ sourceKey, name })),
    gone,
    refused,
  };
}

export interface ProposalOperationParams {
  readonly proposal: Declarations;
  readonly sourceKey: string;
}

export function proposalOperation({
  proposal,
  sourceKey,
}: ProposalOperationParams): ImportedOperation | undefined {
  for (const declared of proposal.interfaces) {
    for (const operation of declared.operations) {
      const found = findBinding({
        declarations: proposal,
        id: operation.implementationRef ?? '',
      });
      if (found?.binding.sourceKey === sourceKey) {
        return { operation, binding: found.binding };
      }
    }
  }
  return undefined;
}
