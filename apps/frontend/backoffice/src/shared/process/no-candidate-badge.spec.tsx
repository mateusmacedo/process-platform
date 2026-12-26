import { render, screen } from '@testing-library/react';

import { ANY_MEMBER } from '@/shared/api/task-candidates-contract';
import { NoCandidateBadge } from './no-candidate-badge';

describe('NoCandidateBadge', () => {
  it('pede a indicação de quem faz a tarefa sem candidato', () => {
    render(<NoCandidateBadge candidates={[]} />);

    expect(screen.getByText('Indique quem a faz')).toBeTruthy();
  });

  it('não aparece na tarefa que alguém pode assumir', () => {
    render(<NoCandidateBadge candidates={[ANY_MEMBER]} />);

    expect(screen.queryByText('Indique quem a faz')).toBeNull();
  });
});
