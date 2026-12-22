import { CButton, CFormFeedback, CFormSelect } from '@coreui/react';
import { type ReactNode, useId } from 'react';

import type { ActivityType } from '@/shared/api/activity-type-contract';

import {
  type ActivityChoices,
  activityId,
  type ChoiceReading,
  findActivity,
  keepsConnection,
  offeredActivities,
} from '../activity-choices';
import { useActivityChoicesContext } from '../activity-choices-context';
import { type ActivityProblems, activityProblems } from '../activity-problems';
import { activityChange } from '../model/activity-inputs';
import { kindOf } from '../model/block-specs';
import { FIELD_LABEL } from '../model/conversion';
import type { ProcessIssue } from '../model/issues';
import type { ProcessGraph, ProcessNode } from '../process-graph';
import { ConnectionSelect, NOT_CHOSEN } from './activity-connection-select';
import { ActivityInputsEditor } from './activity-inputs-editor';
import { ActivityResult } from './activity-result';
import type { ActivityCommands } from './panel-commands';

interface ReadingNoticeProps<T> {
  readonly reading: ChoiceReading<T>;
  /** "as atividades" ou "as conexões", para o texto da espera e da falha. */
  readonly what: string;
  readonly children: (value: T) => ReactNode;
}

/** A espera e a falha da leitura, ou o conteúdo quando ela chegou. */
function ReadingNotice<T>({
  reading,
  what,
  children,
}: Readonly<ReadingNoticeProps<T>>) {
  if (reading.kind === 'loading') {
    return (
      <output className="d-block small text-body-secondary mb-3">
        {`Carregando ${what}…`}
      </output>
    );
  }
  if (reading.kind === 'failed') {
    return (
      <div role="alert" className="small mb-3">
        <p className="mb-2">{`Não foi possível carregar ${what}. ${reading.message}`}</p>
        <CButton
          color="primary"
          variant="outline"
          size="sm"
          type="button"
          onClick={reading.retry}
        >
          Tentar de novo
        </CButton>
      </div>
    );
  }
  return <>{children(reading.value)}</>;
}

function activityLabel(activity: ActivityType): string {
  return `${activity.title} (versão ${activity.version})`;
}

interface ActivitySelectProps {
  readonly node: ProcessNode;
  readonly activities: readonly ActivityType[];
  readonly choices: ActivityChoices;
  readonly problems: ActivityProblems;
  readonly commands: ActivityCommands;
}

/** A atividade do catálogo que o bloco executa; o envio de mensagem só vê as de mensagem. */
function ActivitySelect({
  node,
  activities,
  choices,
  problems,
  commands,
}: Readonly<ActivitySelectProps>) {
  const id = useId();
  const feedbackId = useId();
  const current = node.data.activityType;
  const offered = offeredActivities({
    activities,
    kind: kindOf(node),
    current,
  });
  const unlisted =
    current !== undefined &&
    current !== NOT_CHOSEN &&
    !offered.some((activity) => activityId(activity) === current);
  const problem = problems.activityProblem;

  function choose(value: string) {
    const next = findActivity({ activities, id: value });
    if (next === undefined) {
      return;
    }
    const inputKeys = new Set(next.input.map((property) => property.name));
    const keepConnection = keepsConnection({
      choices,
      connectionId: node.data.connectionId,
      previous: problems.activity,
      next,
    });
    commands.updateBlock({
      nodeId: node.id,
      patch: activityChange({
        data: node.data,
        activityType: value,
        keepConnection,
        inputKeys,
      }),
    });
  }

  return (
    <div className="mb-3">
      <CFormSelect
        id={id}
        label={FIELD_LABEL.activityType}
        invalid={problem !== null}
        aria-describedby={problem === null ? undefined : feedbackId}
        text={problems.activity?.description}
        value={current ?? NOT_CHOSEN}
        onChange={(event) => choose(event.target.value)}
      >
        <option value={NOT_CHOSEN} disabled>
          Escolha a atividade
        </option>
        {unlisted ? <option value={current}>{current}</option> : null}
        {offered.map((activity) => (
          <option key={activityId(activity)} value={activityId(activity)}>
            {activityLabel(activity)}
          </option>
        ))}
      </CFormSelect>
      {problem === null ? null : (
        <CFormFeedback invalid id={feedbackId} className="d-block">
          {problem}
        </CFormFeedback>
      )}
    </div>
  );
}

export interface ActivityFieldsProps {
  readonly node: ProcessNode;
  readonly graph: ProcessGraph;
  readonly issues: readonly ProcessIssue[];
  readonly commands: ActivityCommands;
}

/**
 * A atividade que a tarefa automatizada ou o envio de mensagem executa: a escolha no catálogo, a conexão do espaço, a
 * expressão de cada campo da entrada e, só para leitura, os campos do resultado que os blocos seguintes leem.
 */
export function ActivityFields({
  node,
  graph,
  issues,
  commands,
}: Readonly<ActivityFieldsProps>) {
  const choices = useActivityChoicesContext();
  const problems = activityProblems({
    kind: kindOf(node),
    data: node.data,
    choices,
  });
  const { activity } = problems;
  return (
    <>
      <ReadingNotice reading={choices.activities} what="as atividades">
        {(activities) => (
          <ActivitySelect
            node={node}
            activities={activities}
            choices={choices}
            problems={problems}
            commands={commands}
          />
        )}
      </ReadingNotice>
      {activity === undefined ? null : (
        <>
          <ReadingNotice reading={choices.connections} what="as conexões">
            {(connections) => (
              <ConnectionSelect
                node={node}
                activity={activity}
                connections={connections}
                problem={problems.connectionProblem}
                commands={commands}
              />
            )}
          </ReadingNotice>
          <ActivityInputsEditor
            node={node}
            activity={activity}
            missing={problems.missingInputs}
            issues={issues}
            commands={commands}
          />
          <ActivityResult node={node} graph={graph} activity={activity} />
        </>
      )}
    </>
  );
}
