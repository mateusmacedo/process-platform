/** Lê o arquivo como `data:` URL. */
export function readAsDataUrl(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => {
      if (typeof reader.result === 'string') {
        resolve(reader.result);
        return;
      }
      reject(new Error(`FileReader returned no data URL for ${file.name}`));
    };
    reader.onerror = () => {
      reject(new Error(`could not read ${file.name}`, { cause: reader.error }));
    };
    reader.readAsDataURL(file);
  });
}

/** O conteúdo do arquivo em base64, sem o cabeçalho da `data:` URL. */
export async function readAsBase64(file: File): Promise<string> {
  const url = await readAsDataUrl(file);
  return url.slice(url.indexOf(',') + 1);
}
