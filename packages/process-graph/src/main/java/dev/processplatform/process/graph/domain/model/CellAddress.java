package dev.processplatform.process.graph.domain.model;

/**
 * O endereço de uma célula de grupo, {@code <campoDoGrupo>/<linha>/<subcampo>},
 * com a linha a partir de 1. O campo do topo continua endereçado pelo id dele.
 */
public final class CellAddress {

  private static final String SEPARATOR = "/";

  private CellAddress() {
  }

  public static String of(String groupId, int row, String subfieldId) {
    return row(groupId, row) + SEPARATOR + subfieldId;
  }

  static String row(String groupId, int row) {
    return groupId + SEPARATOR + row;
  }
}
