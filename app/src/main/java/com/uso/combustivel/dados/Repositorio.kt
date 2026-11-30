package com.uso.combustivel.dados

import com.uso.combustivel.dominio.Abastecimento
import com.uso.combustivel.dominio.removerDuplicados
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** Ponte entre o banco (Room) e o restante do app. As funções normais são bloqueantes: use fora da thread principal. */
class Repositorio(private val banco: BancoBordo) {
    private val dao = banco.dao()

    /** Lista "ao vivo" (já com o nome do posto): atualiza sozinha quando o banco muda. */
    val abastecimentos: Flow<List<Abastecimento>> =
        combine(dao.observarAbastecimentos(), dao.observarPostos()) { lista, postos ->
            val nomes = postos.associateBy { it.id }
            lista.map { it.paraDominio(nomes[it.postoId]?.nome) }
        }

    fun todos(): List<Abastecimento> {
        val postos = dao.postos().associateBy { it.id }
        return dao.abastecimentos().map { it.paraDominio(postos[it.postoId]?.nome) }
    }

    /**
     * Adiciona os registros que ainda não existem (mesmo odômetro, litros e valor pago contam como existente).
     * Devolve quantos foram adicionados e quantos foram ignorados.
     */
    fun adicionarSemDuplicar(novos: List<Abastecimento>): Pair<Int, Int> {
        var resultado = Pair(0, 0)
        banco.runInTransaction(Runnable {
            val (aAdicionar, ignorados) = removerDuplicados(todos(), novos)
            val idsPostos = dao.postos().associate { it.nome to it.id }.toMutableMap()
            for (a in aAdicionar) {
                val nome = a.posto?.trim()?.takeIf { it.isNotEmpty() }
                val postoId: Long? = if (nome == null) null else idsPostos.getOrPut(nome) {
                    dao.inserirPosto(PostoEntity(nome = nome))
                }
                dao.inserir(a.paraEntidade(postoId))
            }
            resultado = Pair(aAdicionar.size, ignorados)
        })
        return resultado
    }

    /**
     * Salva um abastecimento novo (o posto, se houver, é criado na hora ou reaproveitado pelo nome).
     * Devolve o id do registro criado.
     */
    fun salvar(abastecimento: Abastecimento): Long {
        var id = 0L
        banco.runInTransaction(Runnable {
            val nome = abastecimento.posto?.trim()?.takeIf { it.isNotEmpty() }
            val postoId: Long? = if (nome == null) {
                null
            } else {
                dao.postos().firstOrNull { it.nome.equals(nome, ignoreCase = true) }?.id
                    ?: dao.inserirPosto(PostoEntity(nome = nome))
            }
            id = dao.inserir(abastecimento.paraEntidade(postoId))
        })
        return id
    }

    fun apagarTudo() {
        banco.runInTransaction(Runnable {
            dao.apagarAbastecimentos()
            dao.apagarPostos()
        })
    }
}
