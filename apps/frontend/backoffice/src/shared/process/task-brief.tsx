import type { TaskData } from '@/shared/api/task-contract';

import { collectionItemText } from './collection-item';
import { MultilineText } from './multiline-text';
import { StepInstanceLine } from './step-instance-line';
import { taskKindText } from './task-kind-text';

interface BriefTextProps {
  readonly label: string;
  /** Sem o texto, a tela não mostra nem o rótulo. */
  readonly text?: string;
}

function BriefText({ label, text }: Readonly<BriefTextProps>) {
  if (text === undefined) {
    return null;
  }
  return (
    <div className="small">
      <p className="fw-semibold mb-0">{label}</p>
      <MultilineText text={text} />
    </div>
  );
}

export interface TaskBriefProps {
  readonly task: TaskData;
}

/**
 * O que a pessoa lê antes de decidir: a etapa, as instruções e o resultado esperado que o desenho escreveu, o item do
 * "para cada", a instância da etapa que se repete e a recusa da decisão anterior. O nome da etapa só aparece quando o assunto diz outra coisa.
 */
export function TaskBrief({ task }: Readonly<TaskBriefProps>) {
  return (
    <>
      <p className="small text-body-secondary mb-0">
        {taskKindText(task.nodeKind)}, na versão {task.processVersion} do
        processo.
      </p>
      {task.subject === task.stepName ? null : (
        <p className="small mb-0">Etapa: {task.stepName}</p>
      )}
      {task.description === undefined ? null : (
        <p className="small mb-0">{task.description}</p>
      )}
      <BriefText label="Instruções" text={task.instructions} />
      <BriefText label="Resultado esperado" text={task.expectedResult} />
      {task.item === undefined ? null : (
        <p className="small fw-semibold mb-0">
          {collectionItemText(task.item)}
        </p>
      )}
      <StepInstanceLine instance={task.repetition} />
      {task.rejection ? (
        <p role="alert" className="small text-danger mb-0">
          O processo recusou a decisão anterior: {task.rejection}
        </p>
      ) : null}
    </>
  );
}
