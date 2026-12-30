package com.caudadegato.nadapravestir.dados

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import kotlin.random.Random

/** Um look salvo. As peças dele ficam na tabela "look_pecas". */
@Entity(tableName = "looks")
data class Look(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nome: String,
    val criadoEm: Long = System.currentTimeMillis(),
)

/** Liga um look a uma peça. Apagar o look ou a peça apaga só a ligação. */
@Entity(
    tableName = "look_pecas",
    primaryKeys = ["lookId", "pecaId"],
    foreignKeys = [
        ForeignKey(entity = Look::class, parentColumns = ["id"], childColumns = ["lookId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Peca::class, parentColumns = ["id"], childColumns = ["pecaId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("pecaId")],
)
data class LookPeca(val lookId: Long, val pecaId: Long)

data class LookComPecas(
    @Embedded val look: Look,
    @Relation(parentColumn = "id", entityColumn = "lookId") val ligacoes: List<LookPeca>,
) {
    val pecaIds: Set<Long> get() = ligacoes.map { it.pecaId }.toSet()

    /** As peças do look, na ordem das fileiras (de cima para baixo). */
    fun pecas(todas: List<Peca>): List<Peca> {
        val ids = pecaIds
        return todas.filter { it.id in ids }.sortedBy { Fileira.da(it.categoria).ordinal }
    }
}

@Dao
abstract class LookDao {
    @Transaction
    @Query("SELECT * FROM looks ORDER BY criadoEm DESC, id DESC")
    abstract fun todos(): Flow<List<LookComPecas>>

    @Transaction
    @Query("SELECT * FROM looks ORDER BY id")
    abstract suspend fun todosAgora(): List<LookComPecas>

    @Insert
    abstract suspend fun inserir(look: Look): Long

    @Update
    abstract suspend fun atualizar(look: Look)

    @Delete
    abstract suspend fun apagar(look: Look)

    @Insert
    abstract suspend fun inserirPecas(pecas: List<LookPeca>)

    @Query("DELETE FROM look_pecas WHERE lookId = :lookId")
    abstract suspend fun tirarPecas(lookId: Long)

    /** Salva um look novo (id 0) ou troca nome e peças de um que já existe. */
    @Transaction
    open suspend fun salvar(look: Look, pecaIds: Set<Long>): Long {
        val id = if (look.id == 0L) inserir(look) else look.id.also { atualizar(look); tirarPecas(it) }
        inserirPecas(pecaIds.map { LookPeca(id, it) })
        return id
    }
}

/** Fileiras da tela "Montar", de cima para baixo. [altura] = quanto espaço a fileira pede em relação às outras. */
enum class Fileira(val nome: String, val categorias: List<String>, val altura: Float, val padrao: Boolean = false) {
    CHAPEUS("Chapéus", listOf("Chapéus"), 0.7f),
    BRINCOS("Brincos", listOf("Brincos"), 0.6f),
    COLARES("Colares e gargantilhas", listOf("Colares"), 0.7f),
    CASACOS("Casacos", listOf("Casacos"), 1.1f, padrao = true),
    CIMA("Parte de cima", listOf("Blusas", "Camisas"), 1.2f, padrao = true),
    VESTIDOS("Vestidos", listOf("Vestidos"), 1.6f),
    BAIXO("Parte de baixo", listOf("Calças", "Shorts", "Bermudas", "Saias"), 1.3f, padrao = true),
    CALCADOS("Calçados", listOf("Calçados"), 0.8f, padrao = true),
    BOLSAS("Bolsas", listOf("Bolsas"), 0.8f),
    PULSEIRAS("Pulseiras", listOf("Pulseiras"), 0.6f),
    ACESSORIOS("Outros acessórios", listOf("Acessórios"), 0.7f),
    OUTROS("Outros", listOf("Outros"), 0.8f);

    companion object {
        fun da(categoria: String) = entries.firstOrNull { categoria in it.categorias } ?: OUTROS
    }
}

/**
 * "Testar a sorte": sorteia uma peça por fileira.
 * - Fileira travada fica como está (inclusive travada vazia).
 * - Evita repetir a peça que acabou de sair, quando há outra opção.
 * - Vestido substitui parte de cima + parte de baixo: sai um ou outro, nunca os dois (a não ser que estejam travados).
 */
fun sortearLook(
    fileiras: List<Fileira>,
    candidatas: Map<Fileira, List<Long>>,
    travadas: Map<Fileira, Long?>,
    anterior: Map<Fileira, Long?> = emptyMap(),
    sorte: Random = Random,
): Map<Fileira, Long?> {
    fun opcoes(f: Fileira) = candidatas[f].orEmpty()
    val corpo = listOf(Fileira.CIMA, Fileira.BAIXO).filter { it in fileiras }
    val vestido = when {
        Fileira.VESTIDOS !in fileiras -> false
        Fileira.VESTIDOS in travadas -> travadas[Fileira.VESTIDOS] != null
        corpo.any { travadas[it] != null } -> false
        opcoes(Fileira.VESTIDOS).isEmpty() -> false
        corpo.isEmpty() || corpo.any { it !in travadas && opcoes(it).isEmpty() } -> true
        else -> sorte.nextBoolean()
    }
    return fileiras.associateWith { f ->
        when {
            f in travadas -> travadas[f]
            f in corpo && vestido -> null
            f == Fileira.VESTIDOS && !vestido -> null
            else -> opcoes(f).let { o -> o.filter { it != anterior[f] }.ifEmpty { o } }.randomOrNull(sorte)
        }
    }
}
