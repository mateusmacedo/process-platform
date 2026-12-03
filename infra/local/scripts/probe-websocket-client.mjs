// Cliente WebSocket da sonda (Node 24, WebSocket nativo): conecta, guarda as
// mensagens recebidas, fecha depois do tempo pedido e imprime o resultado em JSON.
// Uso: node probe-websocket-client.mjs <url> <milissegundos>
const [url, waitMs] = process.argv.slice(2);
const result = { opened: false, messages: [], closeCode: null };

const socket = new WebSocket(url);

socket.addEventListener('open', () => {
  result.opened = true;
});
socket.addEventListener('message', (event) => {
  result.messages.push(String(event.data));
});
socket.addEventListener('error', () => {
  result.error = true;
});
socket.addEventListener('close', (event) => {
  result.closeCode = event.code;
  console.log(JSON.stringify(result));
  process.exit(0);
});

setTimeout(() => socket.close(1000), Number(waitMs));
