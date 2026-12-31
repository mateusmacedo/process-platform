import { CButton, CFormTextarea } from '@coreui/react';
import { useId, useState } from 'react';

import type { TaskData, TaskField } from '@/shared/api/task-contract';

import { FieldSources } from './field-sources';
import type { FieldInputValue } from './fields';
import { useFieldHelp } from './use-field-help';
import type { RecheckResult } from './use-task-recheck';

export interface FieldHelpProps {
  readonly workspaceId: string;
  readonly task: TaskData;
  readonly field: TaskField;
  readonly value: FieldInputValue | undefined;
  readonly recheck: (fieldId: string) => Promise<RecheckResult>;
  readonly onInsert: (value: string) => void;
}

interface FieldHelpPartProps {
  readonly help: ReturnType<typeof useFieldHelp>;
}

interface SuggestedValueProps extends FieldHelpPartProps {
  readonly current: string;
  readonly onInserted: () => void;
}

function Limitations({ help }: Readonly<FieldHelpPartProps>) {
  return help.content.limitations.map((limitation) => (
    <p key={limitation} className="small mb-0">
      {limitation}
    </p>
  ));
}

function SuggestedValue({
  help,
  current,
  onInserted,
}: Readonly<SuggestedValueProps>) {
  const insert = async (confirmed: boolean) => {
    if (await help.insert(confirmed)) {
      onInserted();
    }
  };
  if (help.confirming) {
    return (
      <fieldset className="small">
        <legend className="small fw-semibold mb-1">
          Substituir o texto do campo
        </legend>
        <p className="mb-1">Texto atual: {current}</p>
        <p className="mb-2">Texto novo: {help.content.value}</p>
        <CButton
          size="sm"
          color="primary"
          className="me-2"
          disabled={help.checking}
          onClick={() => void insert(true)}
        >
          Substituir o texto
        </CButton>
        <CButton
          size="sm"
          color="secondary"
          variant="outline"
          onClick={help.keep}
        >
          Manter o atual
        </CButton>
      </fieldset>
    );
  }
  return (
    <div>
      {help.content.value === '' ? null : (
        <>
          <p className="small mb-1">Sugestão: {help.content.value}</p>
          <CButton
            size="sm"
            color="primary"
            className="me-2"
            disabled={help.checking}
            onClick={() => void insert(false)}
          >
            Inserir no formulário
          </CButton>
        </>
      )}
      <CButton
        size="sm"
        color="secondary"
        variant="outline"
        onClick={help.discard}
      >
        Descartar sugestão
      </CButton>
    </div>
  );
}

function SuggestionProblems({ help }: Readonly<FieldHelpPartProps>) {
  const { errorMessage, failureMessage } = help.suggestion;
  const problem = help.notice ?? errorMessage ?? failureMessage;
  return problem === undefined ? null : (
    <p role="alert" className="small text-danger mb-0">
      {problem}
    </p>
  );
}

interface FieldHelpPanelProps extends FieldHelpProps {
  readonly onClose: () => void;
}

function FieldHelpPanel(props: Readonly<FieldHelpPanelProps>) {
  const { workspaceId, task, field, value, onClose } = props;
  const instructionId = useId();
  const current = typeof value === 'string' ? value : '';
  const help = useFieldHelp({
    ...props,
    taskId: task.taskId,
    fieldId: field.id,
    current,
  });
  const { phase, phaseLabel } = help.suggestion;
  const waiting = !['idle', 'ready', 'failed', 'cancelled', 'expired'].includes(
    phase,
  );
  return (
    <section
      aria-label={`Ajuda para ${field.label}`}
      className="border rounded p-2 d-grid gap-2"
    >
      <CFormTextarea
        id={instructionId}
        label="Instrução (opcional)"
        rows={2}
        value={help.instruction}
        onChange={(event) => help.setInstruction(event.target.value)}
      />
      <div>
        <CButton
          size="sm"
          color="primary"
          variant="outline"
          disabled={waiting}
          onClick={help.ask}
        >
          Gerar sugestão
        </CButton>
      </div>
      <p role="status" className="small mb-0">
        {phaseLabel}
      </p>
      {help.content.excerpts.length > 0 ? (
        <FieldSources
          workspaceId={workspaceId}
          task={task}
          field={field}
          instruction={help.asked}
          excerpts={help.content.excerpts}
        />
      ) : null}
      <Limitations help={help} />
      {help.ready ? (
        <SuggestedValue help={help} current={current} onInserted={onClose} />
      ) : null}
      <SuggestionProblems help={help} />
    </section>
  );
}

/** A ajuda para preencher um campo de texto da tarefa; o campo continua livre para a pessoa escrever. */
export function FieldHelp(props: Readonly<FieldHelpProps>) {
  const [open, setOpen] = useState(false);
  if (open) {
    return <FieldHelpPanel {...props} onClose={() => setOpen(false)} />;
  }
  return (
    <div>
      <CButton
        size="sm"
        color="link"
        className="p-0"
        onClick={() => setOpen(true)}
      >
        Ajudar a preencher: {props.field.label}
      </CButton>
    </div>
  );
}
