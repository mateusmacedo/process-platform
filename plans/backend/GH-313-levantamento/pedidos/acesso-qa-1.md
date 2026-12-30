# Pedido ao qa: testes que falham (passo 1 do pacote do acesso)

Leia as `acesso-regras.md`, o `../desenho-acesso.md` e o retorno do backend do passo 1.

- Reproduza os dois casos das issues: criação repetida depois de queda de rede, e pedido em voo durante a saída da pessoa.
- Convite com queda em cada ponto da seção 2.1, inclusive a conta já criada, com e-mail confirmado e sem pessoa registrada, e a conta com e-mail não confirmado, que **não** pode ser adotada.
- Dois pedidos simultâneos com a mesma chave: um efeito só. Chave repetida com corpo diferente: recusa.
- O `access` atual aceita o pedido que já leva a chave, sem mudar de resultado (entrada 35).
- Cada teste falha na asserção, e não por falta de compilação. Diga no retorno qual comando prova cada um.

## Acréscimo de 30/12/2026, depois do retorno do backend

- O contrato está em `../retornos/acesso-backend-1.md`, com o que cada corpo mínimo devolve hoje.
- A perdedora de uma corrida que falha numa regra de negócio, por já ver o efeito da ganhadora, relê o recibo e devolve a resposta dela. Teste cada família: `404` depois de excluir, `already_member`, nome repetido e versão velha.
- O recibo guarda só os campos que a resposta usa: prove que os ids dos outros membros dos grupos não entram nele.
- Repetição reconhecida, recusa por corpo diferente e pedido ainda em andamento deixam log e medida, sem a chave e sem o corpo.
- O caso da conta já criada afirma o resultado esperado, para falhar na asserção, e não pelo erro que o código lança hoje.
- Os seus substitutos das portas implementam as formas com recibo: a forma `default` sai no passo 2.
