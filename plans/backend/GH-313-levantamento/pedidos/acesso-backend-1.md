# Pedido ao backend: lib da chave e portas do `access` (passo 1 do pacote do acesso)

Leia as `acesso-regras.md` e o `../desenho-acesso.md` inteiro.

- Escreva a lib da seção 1.3 e as portas do núcleo do `access`, com o corpo mínimo para os testes do qa compilarem e falharem na asserção.
- A checagem e o registro da chave são atômicos. Diga no retorno o que acontece com: dois pedidos simultâneos com a mesma chave; a mesma chave com corpo diferente; a queda entre o efeito no Cognito e a gravação do recibo; o recibo vencido.
- O recibo não guarda dado pessoal além do que a resposta já devolve; diga quais campos ficam e por quanto tempo.
- Log e medida da repetição reconhecida, da recusada e da que ainda está em andamento.
