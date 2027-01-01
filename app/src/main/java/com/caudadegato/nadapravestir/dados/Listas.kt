package com.caudadegato.nadapravestir.dados

val CATEGORIAS = listOf(
    "Blusas", "Camisas", "Casacos", "Calças", "Shorts", "Bermudas", "Saias",
    "Vestidos", "Calçados", "Bolsas", "Chapéus", "Brincos", "Colares", "Pulseiras", "Acessórios", "Outros",
)

data class CorNomeada(val nome: String, val hex: String)

/** Família de cor: o primeiro tom é o que entra ao tocar no nome da família. */
data class FamiliaCor(val nome: String, val tons: List<CorNomeada>)

private fun f(nome: String, vararg tons: Pair<String, String>) =
    FamiliaCor(nome, tons.map { CorNomeada(it.first, it.second) })

val FAMILIAS_COR = listOf(
    f("Preto", "Preto" to "#1E1E1E", "Grafite" to "#3A3A3C"),
    f("Branco", "Branco" to "#F7F7F5", "Off-white" to "#F1ECE0", "Creme" to "#F3E5C8"),
    f("Cinza", "Cinza" to "#8E8E8E", "Cinza-claro" to "#C8C8C8", "Cinza-escuro" to "#555555", "Chumbo" to "#45484D"),
    f("Bege", "Bege" to "#D9C3A0", "Areia" to "#D8C7A8", "Cáqui" to "#B5A27A", "Caramelo" to "#B0743A", "Nude" to "#E3BC9A"),
    f("Marrom", "Marrom" to "#7A4E2D", "Chocolate" to "#4E2E1E", "Café" to "#6F4E37", "Terracota" to "#C0603E"),
    f("Vermelho", "Vermelho" to "#C8302B", "Cereja" to "#9E1B32", "Vinho" to "#6E1F2E", "Bordô" to "#5C0F1E"),
    f("Rosa", "Rosa" to "#EE8FB5", "Rosa-claro" to "#F6C6D6", "Rosé" to "#D8A7A7", "Pink" to "#E5348A", "Magenta" to "#C0267E"),
    f("Laranja", "Laranja" to "#EE8031", "Coral" to "#EF6F5E", "Salmão" to "#F49C84", "Ferrugem" to "#A8461E"),
    f("Amarelo", "Amarelo" to "#F2CE3D", "Amarelo-claro" to "#F8E58C", "Mostarda" to "#D2A32A", "Dourado" to "#C9A646"),
    f("Verde", "Verde" to "#3E8E4F", "Verde-claro" to "#9CCB8C", "Verde-escuro" to "#1F5130", "Verde-oliva" to "#6B6B33",
        "Verde-militar" to "#4B5320", "Menta" to "#A8E0C8", "Verde-água" to "#2BB3A3"),
    f("Azul", "Azul" to "#2E5FB4", "Azul-claro" to "#8CB8E0", "Azul-bebê" to "#BBD7F0", "Azul-royal" to "#2443B6",
        "Azul-escuro" to "#1D3768", "Azul-marinho" to "#1F2A4D", "Jeans" to "#4A6A94", "Turquesa" to "#2FB4C8"),
    f("Roxo", "Roxo" to "#7A4FB0", "Lilás" to "#B99AD8", "Lavanda" to "#CFC2E8", "Uva" to "#5A2A6E", "Berinjela" to "#3E1F47"),
    f("Metálico", "Prata" to "#BFC1C2", "Dourado metálico" to "#D4AF37", "Bronze" to "#A9713B"),
)

/** A peça tem tantas cores que nenhuma é a principal. */
val DE_TUDO = CorNomeada("De tudo um pouco", "*")

val TODAS_CORES_PADRAO = FAMILIAS_COR.flatMap { it.tons }

/** Cores que a sugestão automática pode usar: as prontas do app que ainda estão na lista do usuário. */
fun coresParaSugerir(naLista: List<CorNomeada>): List<CorNomeada> {
    val prontas = TODAS_CORES_PADRAO.map { it.nome }.toSet()
    return naLista.filter { it.nome in prontas }
}

val TAGS_PADRAO = listOf(
    "Casual", "Trabalho", "Festa", "Academia", "Ficar em casa", "Praia",
    "Verão", "Inverno", "Meia-estação", "Favorita",
)

/** As cores prontas no formato da tabela "opcoes": cada família ganha um código (f0, f1...) e a ordem é contínua. */
fun coresPadraoComoOpcoes(): List<Opcao> {
    var ordem = 0
    return FAMILIAS_COR.flatMapIndexed { i, fam ->
        fam.tons.map { Opcao(tipo = TipoOpcao.COR, nome = it.nome, hex = it.hex, ordem = ordem++, familia = "f$i") }
    }
}

/** Agrupa as cores da tabela em famílias, na ordem salva. O nome da família é o nome da primeira cor. */
fun agruparFamilias(cores: List<Opcao>): List<List<Opcao>> =
    cores.sortedWith(compareBy({ it.ordem }, { it.id })).groupBy { it.familia }.values.toList()
