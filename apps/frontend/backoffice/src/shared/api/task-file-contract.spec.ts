import { toUploadedFile } from './task-file-contract';

describe('toUploadedFile', () => {
  const body = {
    fileId: 'f-1',
    fieldId: 'a1',
    name: 'a.pdf',
    mediaType: 'application/pdf',
    size: 3,
  };

  it('lê o arquivo enviado e recusa o incompleto', () => {
    expect(toUploadedFile(body)).toEqual(body);
    expect(toUploadedFile({ ...body, size: 0 })).toBeNull();
    expect(toUploadedFile(null)).toBeNull();
  });
});
