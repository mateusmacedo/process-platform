'use client';

import { CFormLabel, CFormSelect } from '@coreui/react';
import { useId } from 'react';

import type { AutomationTemplateData } from '@/shared/api/automation-contract';
import { templateHelpText } from './automation-draft';

export interface TemplateFieldProps {
  readonly templates: readonly AutomationTemplateData[];
  readonly onTemplate: (template: AutomationTemplateData) => void;
}

/** O seletor de modelos, com a descrição de cada um logo abaixo; sem modelos, não aparece. */
export function TemplateField({ templates, onTemplate }: TemplateFieldProps) {
  const id = useId();
  if (templates.length === 0) {
    return null;
  }
  return (
    <div className="mb-3">
      <CFormLabel htmlFor={id}>Começar de um modelo</CFormLabel>
      <CFormSelect
        id={id}
        onChange={(event) => {
          const template = templates.find(
            (item) => item.key === event.target.value,
          );
          if (template !== undefined) {
            onTemplate(template);
          }
        }}
        value=""
      >
        <option value="">Do zero</option>
        {templates.map((template) => (
          <option key={template.key} value={template.key}>
            {template.name}
          </option>
        ))}
      </CFormSelect>
      <ul className="form-text list-unstyled mt-1 mb-0">
        {templates.map((template) => (
          <li key={template.key}>
            <strong>{template.name}:</strong> {templateHelpText(template)}
          </li>
        ))}
      </ul>
    </div>
  );
}
