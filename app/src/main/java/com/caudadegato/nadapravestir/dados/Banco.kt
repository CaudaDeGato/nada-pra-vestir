package com.caudadegato.nadapravestir.dados

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** Uma peça de roupa. As fotos ficam na tabela "imagens". */
@Entity(tableName = "pecas")
data class Peca(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nome: String,
    val categoria: String,
    /** Uma ou mais cores, ex.: "Azul-marinho, Branco" */
    val cor: String,
    /** Os códigos das cores na mesma ordem, ex.: "#1F2A4D,#F7F7F5" ("*" = De tudo um pouco) */
    val corHex: String,
    val marca: String = "",
    val tamanho: String = "",
    val tags: String = "",
    val preco: Double? = null,
    val observacoes: String = "",
    val criadoEm: Long = System.currentTimeMillis(),
    /** "" = no guarda-roupa; "cesto" = para lavar; "conserto" = na costureira/conserto */
    @ColumnInfo(defaultValue = "''") val status: String = "",
    /** Aposentada: some das listas, mas o histórico fica. */
    @ColumnInfo(defaultValue = "0") val arquivada: Boolean = false,
    @ColumnInfo(defaultValue = "''") val tecido: String = "",
    /** Dia da compra (meia-noite UTC, em milissegundos) ou null se não souber. */
    val dataCompra: Long? = null,
    @ColumnInfo(defaultValue = "''") val localCompra: String = "",
    /** "nova", "brecho", "presente", "troca" ou "" (não informado) */
    @ColumnInfo(defaultValue = "''") val origem: String = "",
    /** Símbolos de lavagem marcados, ex.: "lavar-30,alvejar-nao,varal" (ver SimbolosLavagem.kt) */
    @ColumnInfo(defaultValue = "''") val lavagem: String = "",
    /** Observações de cuidado (ex.: "lavar do avesso") */
    @ColumnInfo(defaultValue = "''") val cuidados: String = "",
)

/** As cores da peça, na ordem, cada nome com o seu código. */
fun Peca.listaDeCores(): List<CorNomeada> {
    val nomes = cor.split(",").map { it.trim() }
    val hexes = corHex.split(",").map { it.trim() }
    return nomes.mapIndexed { i, n -> CorNomeada(n, hexes.getOrElse(i) { "#888888" }) }.filter { it.nome.isNotEmpty() }
}

/** A peça com a cor [antiga] trocada pela [nova] (ou sem ela, se for null). Devolve null se a peça não usa essa cor. */
fun Peca.comCorTrocada(antiga: String, nova: CorNomeada?): Peca? {
    val cores = listaDeCores()
    if (cores.none { it.nome == antiga }) return null
    val novas = cores.mapNotNull { if (it.nome == antiga) nova else it }.distinctBy { it.nome }
    return copy(cor = novas.joinToString(", ") { it.nome }, corHex = novas.joinToString(",") { it.hex })
}

object OrigemPeca {
    val OPCOES = listOf("nova" to "Nova", "brecho" to "Brechó", "presente" to "Presente", "troca" to "Troca")
    fun nome(codigo: String) = OPCOES.firstOrNull { it.first == codigo }?.second ?: codigo
}

object StatusPeca {
    const val NORMAL = ""
    const val CESTO = "cesto"
    const val CONSERTO = "conserto"
}

/** Foto da peça em WebP, guardada dentro do banco junto com o nome de arquivo. */
@Entity(
    tableName = "imagens",
    foreignKeys = [ForeignKey(
        entity = Peca::class,
        parentColumns = ["id"],
        childColumns = ["pecaId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("pecaId")],
)
class Imagem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pecaId: Long,
    /** "recorte" (fundo transparente) ou "fundo" (foto com o fundo original) */
    val tipo: String,
    val nomeArquivo: String,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val dados: ByteArray,
)

/** Cores e tags criadas pelo usuário (tipo = "cor" ou "tag"). */
@Entity(tableName = "opcoes")
data class Opcao(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tipo: String,
    val nome: String,
    val hex: String = "",
    val ordem: Int = 0,
    /** Para cores: código da família (ex.: "f3"). O nome da família é o nome da primeira cor dela. */
    @ColumnInfo(defaultValue = "''") val familia: String = "",
)

/** Tipos de linha da tabela "opcoes". */
object TipoOpcao {
    const val COR = "cor"
    const val TAG = "tag"
    /** Antigo (banco v4): cor pronta escondida. Desde o v5 as cores prontas moram no banco e são apagadas de verdade. */
    const val COR_OCULTA = "cor-oculta"
}

object TipoImagem {
    const val RECORTE = "recorte"
    const val FUNDO = "fundo"
    /** Foto da etiqueta de lavagem (opcional) */
    const val ETIQUETA = "etiqueta"
}

data class InfoImagem(val tipo: String, val nomeArquivo: String)

@Dao
abstract class PecaDao {
    @Query("SELECT * FROM pecas ORDER BY criadoEm DESC")
    abstract fun todas(): Flow<List<Peca>>

    @Query("SELECT * FROM pecas ORDER BY id")
    abstract suspend fun todasAgora(): List<Peca>

    @Query("SELECT * FROM pecas WHERE id = :id")
    abstract fun peca(id: Long): Flow<Peca?>

    @Insert
    abstract suspend fun inserir(peca: Peca): Long

    @Update
    abstract suspend fun atualizar(peca: Peca)

    @Delete
    abstract suspend fun apagarSoPeca(peca: Peca)

    @Query("DELETE FROM imagens WHERE pecaId = :pecaId")
    abstract suspend fun apagarImagens(pecaId: Long)

    @Transaction
    open suspend fun apagar(peca: Peca) {
        apagarImagens(peca.id)
        apagarSoPeca(peca)
    }

    @Insert
    abstract suspend fun inserirImagem(imagem: Imagem)

    @Query("SELECT dados FROM imagens WHERE pecaId = :pecaId AND tipo = :tipo LIMIT 1")
    abstract suspend fun dadosImagem(pecaId: Long, tipo: String): ByteArray?

    /** Troca o conteúdo de uma foto (ex.: recorte retocado com o pincel). */
    @Query("UPDATE imagens SET dados = :dados WHERE pecaId = :pecaId AND tipo = :tipo")
    abstract suspend fun trocarImagem(pecaId: Long, tipo: String, dados: ByteArray)

    @Query("DELETE FROM imagens WHERE pecaId = :pecaId AND tipo = :tipo")
    abstract suspend fun apagarImagem(pecaId: Long, tipo: String)

    /** Põe, troca ou tira (se [dados] for null) a foto da etiqueta. */
    @Transaction
    open suspend fun definirEtiqueta(pecaId: Long, dados: ByteArray?) {
        apagarImagem(pecaId, TipoImagem.ETIQUETA)
        if (dados != null) inserirImagem(Imagem(pecaId = pecaId, tipo = TipoImagem.ETIQUETA,
            nomeArquivo = "peca-$pecaId-etiqueta.webp", dados = dados))
    }

    @Query("SELECT tipo, nomeArquivo FROM imagens WHERE pecaId = :pecaId")
    abstract suspend fun infoImagens(pecaId: Long): List<InfoImagem>

    @Query("SELECT * FROM opcoes WHERE tipo = :tipo ORDER BY ordem, id")
    abstract fun opcoes(tipo: String): Flow<List<Opcao>>

    @Query("SELECT * FROM opcoes WHERE tipo = :tipo ORDER BY ordem, id")
    abstract suspend fun opcoesAgora(tipo: String): List<Opcao>

    @Insert
    abstract suspend fun inserirOpcao(opcao: Opcao)

    @Update
    abstract suspend fun atualizarOpcoes(opcoes: List<Opcao>)

    @Delete
    abstract suspend fun apagarOpcao(opcao: Opcao)

    @Query("DELETE FROM opcoes WHERE tipo = :tipo")
    abstract suspend fun apagarOpcoesDoTipo(tipo: String)

    @Query("SELECT * FROM opcoes WHERE tipo = :tipo AND nome = :nome LIMIT 1")
    abstract suspend fun opcao(tipo: String, nome: String): Opcao?

    @Update
    abstract suspend fun atualizarPecas(pecas: List<Peca>)

    /** Troca (ou tira, se [novo] for null) uma tag em todas as peças. */
    @Transaction
    open suspend fun trocarTagNasPecas(antigo: String, novo: String?) {
        val mudadas = todasAgora().mapNotNull { p ->
            val tags = p.tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            if (antigo !in tags) return@mapNotNull null
            val novas = tags.mapNotNull { if (it == antigo) novo else it }.distinct()
            p.copy(tags = novas.joinToString(", "))
        }
        if (mudadas.isNotEmpty()) atualizarPecas(mudadas)
    }

    /** Troca uma cor (ou tira, se [nova] for null) em todas as peças que usam ela. */
    @Transaction
    open suspend fun trocarCorNasPecas(antiga: String, nova: CorNomeada?) {
        val mudadas = todasAgora().mapNotNull { it.comCorTrocada(antiga, nova) }
        if (mudadas.isNotEmpty()) atualizarPecas(mudadas)
    }

    /**
     * Tira das peças as sobras de uma cor apagada que tinha esse nome. Sem isso, criar uma cor com o nome
     * de uma que já foi apagada fazia ela "aparecer sozinha" em todas as peças que usavam a antiga.
     */
    private suspend fun tirarSobrasComNome(nome: String, menos: String? = null) {
        todasAgora().flatMap { it.listaDeCores() }.map { it.nome }.distinct()
            .filter { it.equals(nome, ignoreCase = true) && it != menos }
            .forEach { trocarCorNasPecas(it, null) }
    }

    /** Cria uma cor na lista (e acerta a ordem das [outras], se vierem). Nenhuma peça salva muda de cor por causa disso. */
    @Transaction
    open suspend fun criarCor(cor: Opcao, outras: List<Opcao> = emptyList()) {
        tirarSobrasComNome(cor.nome)
        if (outras.isNotEmpty()) atualizarOpcoes(outras)
        inserirOpcao(cor)
    }

    /** Apaga a cor da lista e tira ela das peças. */
    @Transaction
    open suspend fun apagarCor(cor: Opcao) {
        apagarOpcao(cor)
        trocarCorNasPecas(cor.nome, null)
    }

    @Transaction
    open suspend fun renomearTag(tag: Opcao, novo: String) {
        atualizarOpcoes(listOf(tag.copy(nome = novo)))
        trocarTagNasPecas(tag.nome, novo)
    }

    @Transaction
    open suspend fun apagarTag(tag: Opcao) {
        apagarOpcao(tag)
        trocarTagNasPecas(tag.nome, null)
    }

    /** Muda nome e/ou código de uma cor; as peças que usam ela acompanham. */
    @Transaction
    open suspend fun editarCor(cor: Opcao, novo: String, novoHex: String) {
        tirarSobrasComNome(novo, menos = cor.nome)
        atualizarOpcoes(listOf(cor.copy(nome = novo, hex = novoHex)))
        trocarCorNasPecas(cor.nome, CorNomeada(novo, novoHex))
    }

    @Insert
    abstract suspend fun inserirOpcoes(opcoes: List<Opcao>)

    /** Volta a lista de cores para a original do app. As peças continuam com as cores que já têm. */
    @Transaction
    open suspend fun restaurarCores() {
        apagarOpcoesDoTipo(TipoOpcao.COR)
        apagarOpcoesDoTipo(TipoOpcao.COR_OCULTA)
        inserirOpcoes(coresPadraoComoOpcoes())
    }

    /** Salva a peça e as duas fotos de uma vez só (ou tudo, ou nada). */
    @Transaction
    open suspend fun salvarNova(peca: Peca, recorte: ByteArray, fundo: ByteArray, etiqueta: ByteArray? = null): Long {
        val id = inserir(peca)
        inserirImagem(Imagem(pecaId = id, tipo = TipoImagem.RECORTE, nomeArquivo = "peca-$id-recorte.webp", dados = recorte))
        inserirImagem(Imagem(pecaId = id, tipo = TipoImagem.FUNDO, nomeArquivo = "peca-$id-fundo.webp", dados = fundo))
        if (etiqueta != null) definirEtiqueta(id, etiqueta)
        return id
    }
}

@Database(entities = [Peca::class, Imagem::class, Opcao::class, Look::class, LookPeca::class,
    Registro::class, RegistroPeca::class, Selfie::class], version = BancoDeDados.VERSAO, exportSchema = false)
abstract class BancoDeDados : RoomDatabase() {
    abstract fun pecas(): PecaDao
    abstract fun looks(): LookDao
    abstract fun calendario(): CalendarioDao

    companion object {
        const val NOME_ARQUIVO = "nada_pra_vestir.db"
        const val VERSAO = 8

        /** v1 -> v2: tabela de cores/tags próprias; Shorts e bermudas separados; "Estampado" renomeado. */
        private val MIGRACAO_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `opcoes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `tipo` TEXT NOT NULL, `nome` TEXT NOT NULL, `hex` TEXT NOT NULL, `ordem` INTEGER NOT NULL)")
                db.execSQL("UPDATE pecas SET categoria = 'Shorts' WHERE categoria = 'Shorts e bermudas'")
                db.execSQL("UPDATE pecas SET cor = 'De tudo um pouco', corHex = '*' WHERE cor = 'Estampado'")
            }
        }

        /** v2 -> v3: cores criadas podem ter tons dentro da própria família. */
        private val MIGRACAO_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE opcoes ADD COLUMN familia TEXT NOT NULL DEFAULT ''")
            }
        }

        /** As tags prontas viram linhas da tabela, para poderem ser renomeadas, reordenadas e apagadas. */
        private fun inserirTagsPadrao(db: SupportSQLiteDatabase) {
            TAGS_PADRAO.forEachIndexed { i, nome ->
                db.execSQL("INSERT INTO opcoes (tipo, nome, hex, ordem, familia) VALUES ('tag', ?, '', ?, '')", arrayOf<Any>(nome, i))
            }
        }

        /** v3 -> v4: cesto/conserto e arquivar peça; tags prontas passam a morar no banco. */
        private val MIGRACAO_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE pecas ADD COLUMN status TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE pecas ADD COLUMN arquivada INTEGER NOT NULL DEFAULT 0")
                // As tags criadas pelo usuário vão para depois das prontas.
                db.execSQL("UPDATE opcoes SET ordem = ordem + 100 WHERE tipo = 'tag'")
                db.execSQL("DELETE FROM opcoes WHERE tipo = 'tag' AND nome IN (${TAGS_PADRAO.joinToString(",") { "?" }})",
                    TAGS_PADRAO.toTypedArray())
                inserirTagsPadrao(db)
            }
        }

        private fun inserirCores(db: SupportSQLiteDatabase, cores: List<Opcao>) {
            cores.forEach {
                db.execSQL("INSERT INTO opcoes (tipo, nome, hex, ordem, familia) VALUES ('cor', ?, ?, ?, ?)",
                    arrayOf<Any>(it.nome, it.hex, it.ordem, it.familia))
            }
        }

        /**
         * v4 -> v5: as cores prontas passam a morar no banco (para poder apagar, reordenar e mudar de família).
         * Junta as prontas (menos as escondidas) com os tons criados dentro delas, e depois as famílias criadas.
         */
        private val MIGRACAO_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val ocultas = HashSet<String>()
                db.query("SELECT nome FROM opcoes WHERE tipo = 'cor-oculta'").use { c ->
                    while (c.moveToNext()) ocultas += c.getString(0)
                }
                class Criada(val nome: String, val hex: String, val familia: String)
                val criadas = ArrayList<Criada>()
                db.query("SELECT nome, hex, familia FROM opcoes WHERE tipo = 'cor' ORDER BY ordem, id").use { c ->
                    while (c.moveToNext()) criadas += Criada(c.getString(0), c.getString(1), c.getString(2))
                }
                val familias = ArrayList<List<CorNomeada>>()
                FAMILIAS_COR.forEach { f ->
                    familias += f.tons.filter { it.nome !in ocultas } +
                        criadas.filter { it.familia == f.nome }.map { CorNomeada(it.nome, it.hex) }
                }
                criadas.filter { it.familia.isEmpty() }.forEach { base ->
                    familias += listOf(CorNomeada(base.nome, base.hex)) +
                        criadas.filter { it.familia == base.nome }.map { CorNomeada(it.nome, it.hex) }
                }
                var ordem = 0
                val linhas = familias.filter { it.isNotEmpty() }.flatMapIndexed { i, tons ->
                    tons.map { Opcao(tipo = TipoOpcao.COR, nome = it.nome, hex = it.hex, ordem = ordem++, familia = "f$i") }
                }
                db.execSQL("DELETE FROM opcoes WHERE tipo IN ('cor', 'cor-oculta')")
                inserirCores(db, linhas)
            }
        }

        /** v5 -> v6: detalhes da compra (tecido, data, local, origem) e cuidados (símbolos de lavagem + observação). */
        private val MIGRACAO_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE pecas ADD COLUMN tecido TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE pecas ADD COLUMN dataCompra INTEGER")
                db.execSQL("ALTER TABLE pecas ADD COLUMN localCompra TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE pecas ADD COLUMN origem TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE pecas ADD COLUMN lavagem TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE pecas ADD COLUMN cuidados TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v6 -> v7: looks salvos. */
        private val MIGRACAO_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `looks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `nome` TEXT NOT NULL, `criadoEm` INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `look_pecas` (`lookId` INTEGER NOT NULL, `pecaId` INTEGER NOT NULL, PRIMARY KEY(`lookId`, `pecaId`), " +
                    "FOREIGN KEY(`lookId`) REFERENCES `looks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                    "FOREIGN KEY(`pecaId`) REFERENCES `pecas`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_look_pecas_pecaId` ON `look_pecas` (`pecaId`)")
            }
        }

        /** v7 -> v8: calendário (looks por dia e selfies). */
        private val MIGRACAO_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `registros` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `dia` TEXT NOT NULL, " +
                    "`situacao` TEXT NOT NULL, `lookId` INTEGER, `nome` TEXT NOT NULL DEFAULT '', `criadoEm` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`lookId`) REFERENCES `looks`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_registros_dia` ON `registros` (`dia`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_registros_lookId` ON `registros` (`lookId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `registro_pecas` (`registroId` INTEGER NOT NULL, `pecaId` INTEGER NOT NULL, PRIMARY KEY(`registroId`, `pecaId`), " +
                    "FOREIGN KEY(`registroId`) REFERENCES `registros`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                    "FOREIGN KEY(`pecaId`) REFERENCES `pecas`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_registro_pecas_pecaId` ON `registro_pecas` (`pecaId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `selfies` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `dia` TEXT NOT NULL, " +
                    "`registroId` INTEGER, `nomeArquivo` TEXT NOT NULL, `criadoEm` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`registroId`) REFERENCES `registros`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_selfies_dia` ON `selfies` (`dia`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_selfies_registroId` ON `selfies` (`registroId`)")
            }
        }

        /** [arquivo] = nome do banco do app, ou o caminho completo de outro (ex.: o que veio num ZIP). */
        fun abrir(context: Context, arquivo: String = NOME_ARQUIVO): BancoDeDados =
            Room.databaseBuilder(context, BancoDeDados::class.java, arquivo)
                .addMigrations(MIGRACAO_1_2, MIGRACAO_2_3, MIGRACAO_3_4, MIGRACAO_4_5, MIGRACAO_5_6, MIGRACAO_6_7, MIGRACAO_7_8)
                .addCallback(object : RoomDatabase.Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        inserirTagsPadrao(db)
                        inserirCores(db, coresPadraoComoOpcoes())
                    }
                })
                .build()
    }
}
