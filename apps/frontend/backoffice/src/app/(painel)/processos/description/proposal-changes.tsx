import { useSession } from '@/core/session/session-context';
import { candidatesText } from '@/shared/process/task-candidates-text';
import { useWorkspaceDirectory } from '@/shared/process/workspace-directory';

import { useActivityChoicesContext } from '../activity-choices-context';
import { activityNameOf } from '../activity-switch';
import type { BlockData, StepCandidate } from '../model/blocks';
import type { ProcessDocument } from '../model/document';
import { proposalChanges } from './model/proposal-changes';

export interface ProposalChangesProps {
  readonly document: ProcessDocument;
  readonly proposed: ProcessDocument;
  readonly levelPath: readonly string[];
}

/** "Antes" e "Depois" de cada alteração, em texto e nesta ordem para o leitor de tela. */
export function ProposalChanges({
  document,
  proposed,
  levelPath,
}: Readonly<ProposalChangesProps>) {
  const reading = useWorkspaceDirectory();
  const { user } = useSession();
  const activityName = activityNameOf(useActivityChoicesContext());
  const directory = reading.kind === 'ready' ? reading.directory : null;

  function candidateName(candidate: StepCandidate): string {
    if (candidate.expression !== undefined) {
      return candidate.expression;
    }
    if (candidate.kind === 'card-assignee') {
      return 'O responsável do cartão';
    }
    return candidatesText({
      candidates: [{ kind: candidate.kind, id: candidate.id ?? null }],
      directory,
      viewer: { personId: user?.personId },
    });
  }

  function responsibleText(data: BlockData): string {
    if (data.candidates === undefined) {
      return data.assignee === undefined
        ? 'Qualquer membro'
        : candidateName(data.assignee);
    }
    return data.candidates.map(candidateName).join(', ') || 'Ninguém';
  }

  const changes = proposalChanges({
    document,
    proposed,
    levelPath,
    responsibleText,
    activityText: (id) => activityName(id) ?? id,
  });
  if (changes.length === 0) {
    return null;
  }
  return (
    <ul className="list-group list-group-flush mb-2">
      {changes.map((change) => (
        <li key={change.key} className="list-group-item px-2 py-1 small">
          <span className="fw-semibold">{`${change.block}: ${change.subject}`}</span>
          {change.removal ? (
            <span className="badge text-bg-danger ms-2">Removido</span>
          ) : (
            <dl className="mb-0">
              <dt className="d-inline fw-normal text-body-secondary">Antes</dt>{' '}
              <dd className="d-inline">{change.before}</dd>
              <br />
              <dt className="d-inline fw-normal text-body-secondary">Depois</dt>{' '}
              <dd className="d-inline mb-0">{change.after}</dd>
            </dl>
          )}
        </li>
      ))}
    </ul>
  );
}
