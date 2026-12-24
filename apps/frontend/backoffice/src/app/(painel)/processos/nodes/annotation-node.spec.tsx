import { render, screen } from '@testing-library/react';

import { AnnotationNode } from './annotation-node';
import { symbolClasses } from './symbol-test-kit';

type AnnotationNodeProps = Parameters<typeof AnnotationNode>[0];

function renderAnnotation(label: string) {
  const props = { data: { label } } as unknown as AnnotationNodeProps;
  return render(<AnnotationNode {...props} />);
}

describe('AnnotationNode', () => {
  it('mostra o texto da nota ao lado do colchete da notação', () => {
    const { container } = renderAnnotation('Revisar o contrato');

    expect(screen.getByText('Revisar o contrato')).toBeTruthy();
    expect(symbolClasses(container)).toEqual([
      'process-symbol',
      'process-symbol--annotation',
      'process-symbol--marker-none',
    ]);
  });

  it('avisa que a nota está vazia', () => {
    renderAnnotation('  ');

    expect(screen.getByText('Anotação vazia')).toBeTruthy();
  });
});
