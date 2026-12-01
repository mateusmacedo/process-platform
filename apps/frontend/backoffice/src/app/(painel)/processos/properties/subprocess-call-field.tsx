import { CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';

import { useCallableProcesses } from '../callable-processes';
import { callPatch } from '../model/subprocess-call';
import type { ProcessNode } from '../process-graph';
import type { PanelCommands } from './panel-commands';

/** Valor do desenho embutido no seletor; as versões chamadas usam `<processo>:<versão>`. */
const EMBEDDED = '';

export interface SubprocessCallFieldProps {
  readonly node: ProcessNode;
  readonly commands: Pick<PanelCommands, 'updateBlock'>;
}

/**
 * De onde vem o desenho do subprocesso: desenhado aqui ou copiado de uma versão publicada de outro processo. A cópia
 * fica congelada; editar o desenho de dentro desliga a chamada.
 */
export function SubprocessCallField({
  node,
  commands,
}: Readonly<SubprocessCallFieldProps>) {
  const id = useId();
  const callable = useCallableProcesses();
  const [error, setError] = useState('');
  const { called } = node.data;
  const value = called ? `${called.definitionId}:${called.version}` : EMBEDDED;

  function choose(next: string) {
    setError('');
    if (next === EMBEDDED) {
      commands.updateBlock({ nodeId: node.id, patch: { called: undefined } });
      return;
    }
    const separator = next.lastIndexOf(':');
    const definitionId = next.slice(0, separator);
    const version = Number(next.slice(separator + 1));
    const process = callable.find((item) => item.definitionId === definitionId);
    const result = process ? callPatch({ callable: process, version }) : null;
    if (result === null) {
      return;
    }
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
    <CFormSelect
      id={id}
      label="Desenho do subprocesso"
      value={value}
      text={help}
      invalid={error !== ''}
      feedbackInvalid={error}
      onChange={(event) => choose(event.target.value)}
    >
      <option value={EMBEDDED}>Desenhado aqui</option>
      {called &&
      !callable.some((item) => item.definitionId === called.definitionId) ? (
        <option
          value={value}
        >{`${called.name}, versão ${called.version}`}</option>
      ) : null}
      {callable.map((process) => (
        <optgroup key={process.definitionId} label={process.name}>
          {[...process.versions]
            .sort((a, b) => b.version - a.version)
            .map((version) => (
              <option
                key={version.version}
                value={`${process.definitionId}:${version.version}`}
              >
                {`${process.name}, versão ${version.version}`}
              </option>
            ))}
        </optgroup>
      ))}
    </CFormSelect>
  );
}
