import { formatBytes } from './file-size';
import { MAX_FILE_BYTES } from './file-types';

describe('formatBytes', () => {
  it('escolhe a unidade pelo tamanho', () => {
    expect(formatBytes(512)).toBe('512 B');
    expect(formatBytes(1536)).toBe('1,5 KB');
    expect(formatBytes(MAX_FILE_BYTES)).toBe('500 KB');
    expect(formatBytes(2 * 1024 * 1024)).toBe('2 MB');
  });
});
