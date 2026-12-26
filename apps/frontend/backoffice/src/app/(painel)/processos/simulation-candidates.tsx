import type {
  CandidateLookup,
  LookedUpCandidate,
  LookupProblem,
  SimulatedCandidate,
} from '@/shared/api/process-simulation-contract';
import {
  CANDIDATE_KIND_LABELS,
  candidateEntriesOf,
  candidateText,
} from '@/shared/process/task-candidates-text';
import {
  entryName,
  useWorkspaceDirectory,
  type WorkspaceDirectory,
} from '@/shared/process/workspace-directory';

/** A simulação não é de ninguém: cada pessoa aparece pelo nome, inclusive quem simula. */
const NO_VIEWER = {};

/** Por que a regra não disse quem é; a que passou do limite diz os primeiros. */
const PROBLEM_TEXT: Readonly<Record<LookupProblem, string>> = {
  expression_failed: 'a expressão não pôde ser calculada',
  invalid_result: 'a expressão não disse quem é',
  over_limit: 'só os 20 primeiros',
};

interface SimulatedTextParams {
  readonly candidate: SimulatedCandidate;
  readonly directory: WorkspaceDirectory | null;
}

function isLookedUp(
  candidate: SimulatedCandidate,
): candidate is LookedUpCandidate {
  return 'lookup' in candidate;
}

interface NamedParams {
  readonly kind: LookedUpCandidate['kind'];
  readonly value: string;
  readonly directory: WorkspaceDirectory | null;
}

/** O nome que a lista do espaço dá a um id; o que ela não conhece aparece como a regra o disse. */
function named({ kind, value, directory }: NamedParams): string {
  const entries =
    directory === null ? [] : candidateEntriesOf({ directory, kind });
  return entryName({ entries, id: value }) ?? value;
}

interface DetailsParams {
  readonly lookup: CandidateLookup;
  readonly directory: WorkspaceDirectory | null;
}

/** De qual unidade a pessoa precisa ser e o que a regra não conseguiu dizer. */
function detailsOf({ lookup, directory }: DetailsParams): string {
  const { sameUnitAs, problem } = lookup;
  const details = [
    ...(sameUnitAs === null
      ? []
      : [
          `da unidade de ${named({ kind: 'person', value: sameUnitAs, directory })}`,
        ]),
    ...(problem === null ? [] : [PROBLEM_TEXT[problem]]),
  ];
  return details.length === 0 ? '' : ` (${details.join('; ')})`;
}

function lookedUpText(
  { kind, lookup }: LookedUpCandidate,
  directory: WorkspaceDirectory | null,
): string {
  const names = lookup.values.map((value) => named({ kind, value, directory }));
  const label = CANDIDATE_KIND_LABELS[kind].singular;
  const who = [label, names.join(' ou ')].filter((text) => text !== '');
  return `${who.join(' ')}${detailsOf({ lookup, directory })}`;
}

function simulatedText({ candidate, directory }: SimulatedTextParams): string {
  if (isLookedUp(candidate)) {
    return lookedUpText(candidate, directory);
  }
  const { kind, id } = candidate;
  return kind === 'card-assignee'
    ? 'O responsável do cartão'
    : candidateText({
        candidate: { kind, id },
        directory,
        viewer: NO_VIEWER,
      });
}

export interface SimulationCandidatesProps {
  readonly candidates: readonly SimulatedCandidate[];
}

/** Quem poderia assumir a tarefa da etapa aberta, com o nome que a lista do espaço dá. */
export function SimulationCandidates({
  candidates,
}: Readonly<SimulationCandidatesProps>) {
  const reading = useWorkspaceDirectory();
  const directory = reading.kind === 'ready' ? reading.directory : null;
  const names = candidates.map((candidate) =>
    simulatedText({ candidate, directory }),
  );
  return (
    <div className="small text-body-secondary">
      <p className="mb-0">{`Quem pode assumir: ${names.join(', ')}`}</p>
      {candidates.some(isLookedUp) ? (
        <p className="mb-0">
          A execução procura no diretório do espaço os candidatos por regra; a
          simulação só mostra o que ela perguntaria, com você no lugar de quem
          iniciou.
        </p>
      ) : null}
    </div>
  );
}
