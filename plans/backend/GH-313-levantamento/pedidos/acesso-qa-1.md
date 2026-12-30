# Pedido ao qa: testes que falham (passo 1 do pacote do acesso)

Leia as `acesso-regras.md`, o `../desenho-acesso.md` e o retorno do backend do passo 1.

- Reproduza os dois casos das issues: criação repetida depois de queda de rede, e pedido em voo durante a saída da pessoa.
- Convite com queda em cada ponto da seção 2.1, inclusive a conta já criada, com e-mail confirmado e sem pessoa registrada, e a conta com e-mail não confirmado, que **não** pode ser adotada.
- Dois pedidos simultâneos com a mesma chave: um efeito só. Chave repetida com corpo diferente: recusa.
- O `access` atual aceita o pedido que já leva a chave, sem mudar de resultado (entrada 35).
- Cada teste falha na asserção, e não por falta de compilação. Diga no retorno qual comando prova cada um.
