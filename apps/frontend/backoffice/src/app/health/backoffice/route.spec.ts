// @vitest-environment node
import { GET as health } from '../route';
import { GET } from './route';

describe('GET /health/backoffice', () => {
  it('é a mesma saúde de /health', () => {
    expect(GET).toBe(health);
  });
});
