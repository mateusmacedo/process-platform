package dev.processplatform.integration.consumer.adapters.out.http;

import java.util.List;

import io.smallrye.mutiny.Uni;

/**
 * A resolução do nome do destino em endereços, A e AAAA. Quem põe a consulta no
 * DNS é o adaptador; a proteção de destino só recebe os endereços.
 *
 * <p>
 * NOTE: a lista vazia quer dizer que o nome não existe (NXDOMAIN), que é uma
 * recusa definitiva. A falha da consulta (tempo esgotado, servidor
 * indisponível)
 * é uma falha de rede, que a tentativa repete.
 */
interface AddressLookup {

  Uni<List<String>> addressesOf(String host);
}
