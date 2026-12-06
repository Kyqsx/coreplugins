package br.com.coreplugins.minas;

/** Papel deste servidor: onde a mina existe (MINA) ou só menu/ir (SPAWN). */
public enum Modo {
    MINA, SPAWN;

    public static Modo de(String texto) {
        if (texto != null && texto.trim().equalsIgnoreCase("SPAWN")) {
            return SPAWN;
        }
        return MINA;
    }
}
