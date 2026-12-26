import { CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';

import {
  type CallableSource,
  useCallableProcesses,
} from '../callable-processes';
import type { CalledProcess, CancelPropagation } from '../model/blocks';
import { FIELD_LABEL } from '../model/conversion';
import type { ProcessIssue } from '../model/issues';
import { callPatch } from '../model/subprocess-call';
import type { ProcessNode } from '../process-graph';
import { blockIssue } from './block-issue';
import type { PanelCommands } from './panel-commands';
import { problemProps } from './problem-props';

/** Valor do desenho embutido no seletor; as versões chamadas usam `<processo>:<versão>`. */
const EMBEDDED = '';

interface OfferedParams {
  readonly callable: CallableSource;
  readonly called: CalledProcess;
}

/** A versão chamada continua na lista; ficou de fora quando foi desativada ou o processo foi arquivado. */
function isOffered({ callable, called }: Readonly<OfferedParams>): boolean {
  return callable.processes.some(
    (item) =>
      item.definitionId === called.definitionId &&
      item.versions.includes(called.version),
  );
}

interface PropagationOption {
  readonly value: CancelPropagation;
  readonly label: string;
  readonly help: string;
}

const PROPAGATIONS: readonly PropagationOption[] = [
  {
    value: 'cancel',
    label: 'Cancelar a filha junto',
    help: 'Quando a execução mãe é cancelada, a filha também é, e a mãe só fecha depois que a filha fecha.',
  },
  {
    value: 'let-finish',
    label: 'Deixar a filha terminar',
    help: 'A filha segue até o fim sozinha, mesmo depois de a mãe fechar, e as tarefas dela continuam abertas.',
  },
];

function isPropagation(value: string): value is CancelPropagation {
  return PROPAGATIONS.some((option) => option.value === value);
}

interface CancelPropagationFieldProps {
  readonly node: ProcessNode;
  readonly commands: Pick<PanelCommands, 'updateBlock'>;
}

/** O que a filha faz quando a mãe é cancelada; o padrão (cancelar junto) não grava nada. */
function CancelPropagationField({
  node,
  commands,
}: Readonly<CancelPropagationFieldProps>) {
  const id = useId();
  const current = node.data.cancelPropagation ?? 'cancel';
  const help = PROPAGATIONS.find((option) => option.value === current)?.help;
  return (
    <CFormSelect
      id={id}
      className="mt-3"
      label={FIELD_LABEL.cancelPropagation}
      value={current}
      text={help}
      onChange={(event) => {
        const chosen = event.target.value;
        if (isPropagation(chosen)) {
          commands.updateBlock({
            nodeId: node.id,
            patch: {
              cancelPropagation: chosen === 'cancel' ? undefined : chosen,
            },
          });
        }
      }}
    >
      {PROPAGATIONS.map((option) => (
        <option key={option.value} value={option.value}>
          {option.label}
        </option>
      ))}
    </CFormSelect>
  );
}

export interface SubprocessCallFieldProps {
  readonly node: ProcessNode;
  readonly issues?: readonly ProcessIssue[];
  readonly commands: Pick<PanelCommands, 'updateBlock'>;
}

/**
 * De onde vem o desenho do subprocesso: desenhado aqui ou copiado de uma versão publicada de outro processo. A cópia
 * fica congelada; editar o desenho de dentro desliga a chamada. Com a versão chamada, o subprocesso roda como execução
 * filha, e o campo "Se a execução mãe for cancelada" diz se a filha é cancelada junto ou termina sozinha.
 */
export function SubprocessCallField({
  node,
  issues,
  commands,
}: Readonly<SubprocessCallFieldProps>) {
  const id = useId();
  const callable = useCallableProcesses();
  const [error, setError] = useState('');
  const [reading, setReading] = useState(false);
  const { called } = node.data;
  const start = blockIssue({ issues, code: 'call-start', nodeId: node.id });
  const problem = error === '' ? start?.message : error;
  const value = called ? `${called.definitionId}:${called.version}` : EMBEDDED;

  async function choose(next: string) {
    setError('');
    if (next === EMBEDDED) {
      commands.updateBlock({
        nodeId: node.id,
        patch: { called: undefined, cancelPropagation: undefined },
      });
      return;
    }
    const separator = next.lastIndexOf(':');
    const definitionId = next.slice(0, separator);
    const version = Number(next.slice(separator + 1));
    const process = callable.processes.find(
      (item) => item.definitionId === definitionId,
    );
    if (process === undefined) {
      return;
    }
    setReading(true);
    const loaded = await callable.readVersion({ definitionId, version });
    setReading(false);
    if (loaded.kind === 'failed') {
      setError(loaded.message);
      return;
    }
    const result = callPatch({
      called: { definitionId, name: process.name, version },
      documentText: loaded.documentText,
    });
    if (!result.ok) {
      setError(result.message);
      return;
    }
    commands.updateBlock({ nodeId: node.id, patch: result.patch });
  }

  const help = called
    ? `Cópia da versão ${called.version} de ${called.name}. Editar o desenho de dentro desliga a chamada.`
    : 'Desenhado aqui, em "Abrir subprocesso".';

  return (
    <>
      <CFormSelect
        id={id}
        label="Desenho do subprocesso"
        value={value}
        text={help}
        disabled={reading}
        {...problemProps({ controlId: id, message: problem })}
        onChange={(event) => {
          void choose(event.target.value);
        }}
      >
        <option value={EMBEDDED}>Desenhado aqui</option>
        {called && !isOffered({ callable, called }) ? (
          <option
            value={value}
          >{`${called.name}, versão ${called.version}`}</option>
        ) : null}
        {callable.processes.map((process) => (
          <optgroup key={process.definitionId} label={process.name}>
            {[...process.versions]
              .sort((a, b) => b - a)
              .map((version) => (
                <option
                  key={version}
                  value={`${process.definitionId}:${version}`}
                >
                  {`${process.name}, versão ${version}`}
                </option>
              ))}
          </optgroup>
        ))}
      </CFormSelect>
      {called ? (
        <CancelPropagationField node={node} commands={commands} />
      ) : null}
    </>
  );
}
