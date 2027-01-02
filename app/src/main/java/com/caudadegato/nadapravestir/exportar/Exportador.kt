package com.caudadegato.nadapravestir.exportar

import android.content.Context
import android.net.Uri
import com.caudadegato.nadapravestir.dados.BancoDeDados
import com.caudadegato.nadapravestir.dados.OrigemPeca
import com.caudadegato.nadapravestir.dados.Peca
import com.caudadegato.nadapravestir.imagem.Selfies
import com.caudadegato.nadapravestir.ui.simbolosDaPeca
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * "Exportar tudo": um ZIP com
 *  - imagens/   todas as fotos das peças em .webp (recorte e com fundo)
 *  - pecas.json e pecas.csv com os dados
 *  - looks.json e looks.csv com os looks salvos
 *  - calendario.json, calendario.csv e selfies/ com o que foi usado e planejado em cada dia
 *  - configuracoes.json com o tema, o lembrete e as outras escolhas
 *  - banco/nada_pra_vestir.db  cópia do banco SQLite inteiro
 *  - LEIA-ME.txt
 * O [Importador] lê o banco, as selfies e as configurações; o resto é para abrir fora do app.
 */
object Exportador {
    suspend fun exportarTudo(context: Context, banco: BancoDeDados, destino: Uri): Int = withContext(Dispatchers.IO) {
        val dao = banco.pecas()
        val pecas = dao.todasAgora()
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
        val dia = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

        // Garante que tudo o que está pendente vai para o arquivo principal do banco.
        // A primeira coluna diz se alguma leitura atrapalhou; aí a cópia sairia sem as últimas mudanças, então tenta de novo.
        fun juntar() = banco.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() && it.getInt(0) == 0 }
        var tentativas = 0
        while (!juntar()) {
            check(++tentativas < 20) { "o banco está ocupado, tente de novo" }
            delay(100)
        }

        context.contentResolver.openOutputStream(destino)!!.use { out ->
            ZipOutputStream(out).use { zip ->
                val json = JSONArray()
                val csv = StringBuilder("id,nome,categoria,cor,marca,tamanho,tags,preco,observacoes,criado_em,status,arquivada,tecido,data_compra,local_compra,origem,lavagem,cuidados,foto_recorte,foto_fundo,foto_etiqueta\n")
                for (p in pecas) {
                    val infos = dao.infoImagens(p.id)
                    val nomes = HashMap<String, String>()
                    for (info in infos) {
                        val dados = dao.dadosImagem(p.id, info.tipo) ?: continue
                        zip.putNextEntry(ZipEntry("imagens/${info.nomeArquivo}"))
                        zip.write(dados)
                        zip.closeEntry()
                        nomes[info.tipo] = "imagens/${info.nomeArquivo}"
                    }
                    val criado = iso.format(Date(p.criadoEm))
                    val dataCompra = p.dataCompra?.let { dia.format(Date(it)) } ?: ""
                    val lavagem = simbolosDaPeca(p.lavagem).map { it.legenda }
                    json.put(JSONObject().apply {
                        put("id", p.id); put("nome", p.nome); put("categoria", p.categoria)
                        put("cores", JSONArray(p.cor.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                            .zip(p.corHex.split(",").map { it.trim() } + List(20) { "" })
                            .map { (nome, hex) -> JSONObject().put("nome", nome).put("hex", hex) }))
                        put("marca", p.marca)
                        put("tamanho", p.tamanho)
                        put("tags", JSONArray(p.tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }))
                        put("preco", p.preco ?: JSONObject.NULL); put("observacoes", p.observacoes)
                        put("criadoEm", criado)
                        put("status", p.status.ifEmpty { "guarda-roupa" })
                        put("arquivada", p.arquivada)
                        put("tecido", p.tecido)
                        put("dataCompra", dataCompra.ifEmpty { null } ?: JSONObject.NULL)
                        put("localCompra", p.localCompra)
                        put("origem", if (p.origem.isEmpty()) JSONObject.NULL else OrigemPeca.nome(p.origem))
                        put("lavagem", JSONArray(lavagem))
                        put("cuidados", p.cuidados)
                        put("fotoRecorte", nomes["recorte"] ?: JSONObject.NULL)
                        put("fotoFundo", nomes["fundo"] ?: JSONObject.NULL)
                        put("fotoEtiqueta", nomes["etiqueta"] ?: JSONObject.NULL)
                    })
                    csv.append(listOf(
                        p.id.toString(), p.nome, p.categoria, p.cor, p.marca, p.tamanho, p.tags,
                        p.preco?.toString() ?: "", p.observacoes, criado,
                        p.status.ifEmpty { "guarda-roupa" }, if (p.arquivada) "sim" else "não",
                        p.tecido, dataCompra, p.localCompra, OrigemPeca.nome(p.origem), lavagem.joinToString("; "), p.cuidados,
                        nomes["recorte"] ?: "", nomes["fundo"] ?: "", nomes["etiqueta"] ?: "",
                    ).joinToString(",") { campoCsv(it) }).append('\n')
                }
                texto(zip, "pecas.json", JSONObject().put("app", "Nada Pra Vestir").put("pecas", json).toString(2))
                // BOM no começo para o Excel abrir os acentos certinho
                texto(zip, "pecas.csv", "﻿" + csv)

                val looksJson = JSONArray()
                val looksCsv = StringBuilder("id,nome,criado_em,ids_das_pecas,pecas\n")
                for (l in banco.looks().todosAgora()) {
                    val doLook = l.pecas(pecas)
                    val criado = iso.format(Date(l.look.criadoEm))
                    looksJson.put(JSONObject().apply {
                        put("id", l.look.id); put("nome", l.look.nome); put("criadoEm", criado)
                        put("pecas", JSONArray(doLook.map { JSONObject().put("id", it.id).put("nome", it.nome) }))
                    })
                    looksCsv.append(listOf(l.look.id.toString(), l.look.nome, criado,
                        doLook.joinToString("; ") { it.id.toString() }, doLook.joinToString("; ") { it.nome },
                    ).joinToString(",") { campoCsv(it) }).append('\n')
                }
                texto(zip, "looks.json", JSONObject().put("app", "Nada Pra Vestir").put("looks", looksJson).toString(2))
                texto(zip, "looks.csv", "\uFEFF" + looksCsv)

                // Calendário: um look por linha, e as selfies originais numa pasta.
                val selfies = banco.calendario().selfiesAgora().filter { Selfies.arquivo(context, it).exists() }
                for (s in selfies) {
                    zip.putNextEntry(ZipEntry("selfies/${s.nomeArquivo}"))
                    Selfies.arquivo(context, s).inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
                val calendarioJson = JSONArray()
                val calendarioCsv = StringBuilder("dia,situacao,look,ids_das_pecas,pecas,selfies\n")
                fun linha(dia: String, situacao: String, nome: String, doLook: List<Peca>, fotos: List<String>) {
                    calendarioJson.put(JSONObject().apply {
                        put("dia", dia); put("situacao", situacao); put("look", nome)
                        put("pecas", JSONArray(doLook.map { JSONObject().put("id", it.id).put("nome", it.nome) }))
                        put("selfies", JSONArray(fotos))
                    })
                    calendarioCsv.append(listOf(dia, situacao, nome, doLook.joinToString("; ") { it.id.toString() },
                        doLook.joinToString("; ") { it.nome }, fotos.joinToString("; ")).joinToString(",") { campoCsv(it) }).append('\n')
                }
                for (r in banco.calendario().todosAgora()) {
                    linha(r.registro.dia, r.registro.situacao, r.registro.nome, r.pecas(pecas),
                        selfies.filter { it.registroId == r.registro.id }.map { "selfies/${it.nomeArquivo}" })
                }
                // Selfies de dias sem look
                selfies.filter { it.registroId == null }.groupBy { it.dia }.forEach { (dia, fotos) ->
                    linha(dia, "só selfie", "", emptyList(), fotos.map { "selfies/${it.nomeArquivo}" })
                }
                texto(zip, "calendario.json", JSONObject().put("app", "Nada Pra Vestir").put("calendario", calendarioJson).toString(2))
                texto(zip, "calendario.csv", "\uFEFF" + calendarioCsv)
                texto(zip, "configuracoes.json", Configuracoes.paraJson(context))
                texto(zip, "LEIA-ME.txt", LEIA_ME)

                val arquivoBanco = context.getDatabasePath(BancoDeDados.NOME_ARQUIVO)
                if (arquivoBanco.exists()) {
                    zip.putNextEntry(ZipEntry("banco/${BancoDeDados.NOME_ARQUIVO}"))
                    arquivoBanco.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
        pecas.size
    }

    private fun texto(zip: ZipOutputStream, nome: String, conteudo: String) {
        zip.putNextEntry(ZipEntry(nome))
        zip.write(conteudo.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun campoCsv(s: String): String =
        if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    private val LEIA_ME = """
        Nada Pra Vestir — exportação completa

        imagens/      Fotos de cada peça em WebP. "recorte" = sem fundo; "fundo" = foto com o fundo original;
                      "etiqueta" = foto da etiqueta de lavagem (quando tiver).
        pecas.json    Todos os dados das peças (abre em qualquer editor de texto).
        pecas.csv     Os mesmos dados em planilha (Excel, Google Planilhas, LibreOffice).
        looks.json    Os looks salvos e quais peças cada um usa.
        looks.csv     Os mesmos looks em planilha.
        calendario.json  O que você usou e planejou em cada dia, com as peças e as selfies.
        calendario.csv   O mesmo calendário em planilha.
        selfies/      As selfies originais, sem comprimir.
        configuracoes.json  Tema, lembrete e outras escolhas de Configurações.
        banco/        Cópia do banco SQLite do app (abre no "DB Browser for SQLite").

        Para voltar tudo para o app: Mais > Importar dados, e escolha este ZIP.
        Tudo aqui é formato aberto: dá para usar mesmo se o app deixar de existir.
    """.trimIndent()
}
