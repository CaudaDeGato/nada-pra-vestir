package com.caudadegato.nadapravestir.dados

import androidx.room.ColumnInfo
import androidx.room.Dao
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
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.time.DayOfWeek

object Situacao {
    const val USADO = "usado"
    const val PLANEJADO = "planejado"
}

/**
 * Um look num dia do calendário (pode ter vários no mesmo dia).
 * As peças são uma cópia: editar ou apagar o look salvo depois não muda o que foi vestido.
 */
@Entity(
    tableName = "registros",
    foreignKeys = [ForeignKey(entity = Look::class, parentColumns = ["id"], childColumns = ["lookId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("dia"), Index("lookId")],
)
data class Registro(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** "2027-01-31" */
    val dia: String,
    /** "usado" ou "planejado". Planejado de um dia que já passou fica perguntando "Usou?". */
    val situacao: String,
    /** Look salvo de onde veio, ou null se foi montado na hora. */
    val lookId: Long? = null,
    /** Nome do look na época ("" se foi montado na hora). */
    @ColumnInfo(defaultValue = "''") val nome: String = "",
    val criadoEm: Long = System.currentTimeMillis(),
) {
    val data: LocalDate get() = LocalDate.parse(dia)
    val usado get() = situacao == Situacao.USADO

    /** Planejado que passou e ainda não foi respondido. */
    fun pendente(hoje: LocalDate) = !usado && data < hoje
}

@Entity(
    tableName = "registro_pecas",
    primaryKeys = ["registroId", "pecaId"],
    foreignKeys = [
        ForeignKey(entity = Registro::class, parentColumns = ["id"], childColumns = ["registroId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Peca::class, parentColumns = ["id"], childColumns = ["pecaId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("pecaId")],
)
data class RegistroPeca(val registroId: Long, val pecaId: Long)

/** Selfie de um dia. A foto original fica fora do banco, em files/selfies/[nomeArquivo]. */
@Entity(
    tableName = "selfies",
    foreignKeys = [ForeignKey(entity = Registro::class, parentColumns = ["id"], childColumns = ["registroId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("dia"), Index("registroId")],
)
data class Selfie(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dia: String,
    /** Look do dia a que ela pertence, ou null se for só do dia. */
    val registroId: Long? = null,
    val nomeArquivo: String,
    val criadoEm: Long = System.currentTimeMillis(),
)

data class RegistroComPecas(
    @Embedded val registro: Registro,
    @Relation(parentColumn = "id", entityColumn = "registroId") val ligacoes: List<RegistroPeca>,
) {
    val pecaIds: Set<Long> get() = ligacoes.map { it.pecaId }.toSet()

    fun pecas(todas: List<Peca>): List<Peca> {
        val ids = pecaIds
        return todas.filter { it.id in ids }.sortedBy { Fileira.da(it.categoria).ordinal }
    }
}

/** Situação de um look posto num dia: o que já passou (ou é hoje) foi usado; o futuro é plano. */
fun situacaoPara(dia: LocalDate, hoje: LocalDate) = if (dia > hoje) Situacao.PLANEJADO else Situacao.USADO

/** Ao mudar de dia, um look nunca fica "usado" no futuro; fora isso a situação continua a mesma. */
fun situacaoAoMover(atual: String, dia: LocalDate, hoje: LocalDate) = if (dia > hoje) Situacao.PLANEJADO else atual

/** Em quantos dias foi usado e quando foi o último. Só conta o que foi confirmado. */
data class Usos(val vezes: Int, val ultima: LocalDate?)

fun List<RegistroComPecas>.usos(quais: (RegistroComPecas) -> Boolean): Usos {
    val dias = filter { it.registro.usado && quais(it) }.map { it.registro.dia }.distinct()
    return Usos(dias.size, dias.maxOrNull()?.let(LocalDate::parse))
}

// ---- Contas de calendário (a semana começa no domingo) ----

fun inicioDaSemana(dia: LocalDate): LocalDate = dia.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))

/** As semanas que aparecem na tela do mês, completas, com os dias vizinhos dos outros meses. */
fun semanasDoMes(mes: LocalDate): List<List<LocalDate>> {
    val primeiro = inicioDaSemana(mes.withDayOfMonth(1))
    val ultimo = mes.with(TemporalAdjusters.lastDayOfMonth())
    val semanas = ChronoUnit.WEEKS.between(primeiro, ultimo).toInt() + 1
    return List(semanas) { s -> List(7) { d -> primeiro.plusDays(s * 7L + d) } }
}

@Dao
abstract class CalendarioDao {
    @Transaction
    @Query("SELECT * FROM registros ORDER BY dia, criadoEm, id")
    abstract fun todos(): Flow<List<RegistroComPecas>>

    @Transaction
    @Query("SELECT * FROM registros ORDER BY dia, criadoEm, id")
    abstract suspend fun todosAgora(): List<RegistroComPecas>

    @Transaction
    @Query("SELECT * FROM registros WHERE dia = :dia ORDER BY criadoEm, id")
    abstract suspend fun doDia(dia: String): List<RegistroComPecas>

    @Query("SELECT COUNT(*) FROM registros WHERE situacao = 'planejado' AND dia < :hoje")
    abstract suspend fun contarPendentes(hoje: String): Int

    @Insert
    abstract suspend fun inserir(registro: Registro): Long

    @Update
    abstract suspend fun atualizar(registro: Registro)

    @Insert
    abstract suspend fun inserirPecas(pecas: List<RegistroPeca>)

    @Query("DELETE FROM registro_pecas WHERE registroId = :id")
    abstract suspend fun tirarPecas(id: Long)

    /** Tira o look do dia. As selfies dele ficam soltas no dia. */
    @Query("DELETE FROM registros WHERE id = :id")
    abstract suspend fun apagar(id: Long)

    @Query("UPDATE registros SET situacao = :situacao WHERE id = :id")
    abstract suspend fun mudarSituacao(id: Long, situacao: String)

    @Query("UPDATE registros SET lookId = :lookId, nome = :nome WHERE id = :id")
    abstract suspend fun ligarAoLook(id: Long, lookId: Long, nome: String)

    @Query("SELECT * FROM selfies ORDER BY dia, criadoEm, id")
    abstract fun selfies(): Flow<List<Selfie>>

    @Query("SELECT * FROM selfies ORDER BY dia, criadoEm, id")
    abstract suspend fun selfiesAgora(): List<Selfie>

    @Insert
    abstract suspend fun inserirSelfie(selfie: Selfie): Long

    @Query("DELETE FROM selfies WHERE id = :id")
    abstract suspend fun apagarSelfie(id: Long)

    @Query("UPDATE selfies SET dia = :dia WHERE registroId = :registroId")
    abstract suspend fun moverSelfies(registroId: Long, dia: String)

    @Query("UPDATE selfies SET registroId = :registroId WHERE dia = :dia AND registroId IS NULL")
    abstract suspend fun adotarSelfies(registroId: Long, dia: String)

    /** Põe um look novo no dia (id 0) ou troca as peças de um que já está lá. */
    @Transaction
    open suspend fun salvar(registro: Registro, pecaIds: Set<Long>): Long {
        val primeiro = registro.id == 0L && doDia(registro.dia).isEmpty()
        val id = if (registro.id == 0L) inserir(registro) else registro.id.also { atualizar(registro); tirarPecas(it) }
        inserirPecas(pecaIds.map { RegistroPeca(id, it) })
        // Selfie tirada antes de pôr o look: passa a ser do primeiro look do dia.
        if (primeiro) adotarSelfies(id, registro.dia)
        return id
    }

    /** Muda o look (e as selfies dele) de dia. */
    @Transaction
    open suspend fun mover(registro: Registro, dia: LocalDate, hoje: LocalDate) {
        atualizar(registro.copy(dia = dia.toString(), situacao = situacaoAoMover(registro.situacao, dia, hoje)))
        moverSelfies(registro.id, dia.toString())
    }
}
