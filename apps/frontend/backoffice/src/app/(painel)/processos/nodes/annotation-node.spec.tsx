import { readFileSync } from 'node:fs';
import { join } from 'node:path';

import { render, screen } from '@testing-library/react';

import { AnnotationNode } from './annotation-node';
import { symbolClasses } from './symbol-test-kit';

type AnnotationNodeProps = Parameters<typeof AnnotationNode>[0];

const STYLESHEET = join(import.meta.dirname, '../../../../scss/_custom.scss');
const NOTE = 'Revisar o contrato';

function renderAnnotation(label: string) {
  const props = { data: { label } } as unknown as AnnotationNodeProps;
  return render(<AnnotationNode {...props} />);
}

/** A regra da Anotação na folha do painel, com as cores que o tema do CoreUI daria. */
function annotationStylesheet(): HTMLStyleElement {
  const source = readFileSync(STYLESHEET, 'utf8');
  const start = source.indexOf('\n.process-annotation {');
  if (start < 0) {
    throw new Error('A folha de estilo não tem a regra da Anotação.');
  }
  const stylesheet = document.createElement('style');
  stylesheet.textContent = [
    ':root { --cui-body-color: #212631; --cui-body-bg: #fff; }',
    source.slice(start, source.indexOf('\n}', start) + 2),
  ].join('\n');
  return stylesheet;
}

describe('AnnotationNode', () => {
  it('mostra o texto da nota dentro da forma, sem o colchete pequeno da biblioteca', () => {
    const { container } = renderAnnotation(NOTE);

    expect(screen.getByText(NOTE).className).toBe('process-annotation');
    expect(symbolClasses(container)).toEqual([]);
  });

  it('avisa que a nota está vazia', () => {
    renderAnnotation('  ');

    expect(screen.getByText('Anotação vazia')).toBeTruthy();
  });
});

describe('AnnotationNode: forma', () => {
  let stylesheet: HTMLStyleElement;

  beforeEach(() => {
    stylesheet = annotationStylesheet();
    document.head.append(stylesheet);
  });

  afterEach(() => {
    stylesheet.remove();
  });

  it('é um retângulo aberto à direita, em linha simples contínua', () => {
    renderAnnotation(NOTE);

    const style = getComputedStyle(screen.getByText(NOTE));

    expect([
      style.borderTopStyle,
      style.borderBottomStyle,
      style.borderLeftStyle,
    ]).toEqual(['solid', 'solid', 'solid']);
    expect([
      style.borderTopWidth,
      style.borderBottomWidth,
      style.borderLeftWidth,
    ]).toEqual(['1px', '1px', '1px']);
    expect(style.borderRightStyle).toBe('none');
  });

  it('tem o fundo do canvas, que não fecha o lado aberto', () => {
    renderAnnotation(NOTE);

    const style = getComputedStyle(screen.getByText(NOTE));

    expect(style.backgroundColor).toBe('rgb(255, 255, 255)');
  });
});
