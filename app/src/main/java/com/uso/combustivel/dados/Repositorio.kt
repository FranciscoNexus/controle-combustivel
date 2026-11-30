package com.uso.combustivel.dados

import com.uso.combustivel.dominio.Abastecimento
import com.uso.combustivel.dominio.removerDuplicados

/** Ponte entre o banco (Room) e o restante do app. Chamadas bloqueantes: use fora da thread principal. */
class Repositorio(private val banco: BancoBordo) {
    private val dao = banco.dao()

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

    fun apagarTudo() {
        banco.runInTransaction(Runnable {
            dao.apagarAbastecimentos()
            dao.apagarPostos()
        })
    }
}
