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

    /** Acha o posto pelo nome (sem diferenciar maiúsculas) ou cria um novo. Nome vazio = sem posto. */
    private fun idDoPosto(nomeDigitado: String?, cnpj: String? = null): Long? {
        val nome = nomeDigitado?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val existente = dao.postos().firstOrNull { it.nome.equals(nome, ignoreCase = true) }
        if (existente != null) {
            // O posto já existia sem CNPJ: o cupom ensina o CNPJ a ele (um CNPJ já gravado nunca é trocado).
            if (cnpj != null && existente.cnpj == null) dao.definirCnpjDoPosto(existente.id, cnpj)
            return existente.id
        }
        return dao.inserirPosto(PostoEntity(nome = nome, cnpj = cnpj))
    }

    /** Nome do posto que já foi ligado a este CNPJ (14 dígitos), se houver. */
    fun nomeDoPostoPorCnpj(cnpj: String): String? = dao.postos().firstOrNull { it.cnpj == cnpj }?.nome

    /**
     * Salva um abastecimento (o posto, se houver, é criado na hora ou reaproveitado pelo nome).
     * Com id 0 cria um registro novo; com um id que não existe mais (desfazer uma exclusão) recria o registro
     * com o mesmo id. Devolve o id do registro salvo.
     */
    fun salvar(abastecimento: Abastecimento, cnpjDoPosto: String? = null): Long {
        var id = 0L
        banco.runInTransaction(Runnable {
            id = dao.inserir(abastecimento.paraEntidade(idDoPosto(abastecimento.posto, cnpjDoPosto)))
        })
        return id
    }

    /** Grava as alterações de um abastecimento que já existe (pelo id). */
    fun atualizar(abastecimento: Abastecimento) {
        banco.runInTransaction(Runnable {
            dao.atualizar(abastecimento.paraEntidade(idDoPosto(abastecimento.posto)))
        })
    }

    fun excluir(id: Long) {
        dao.excluirPorId(id)
    }

    fun apagarTudo() {
        banco.runInTransaction(Runnable {
            dao.apagarAbastecimentos()
            dao.apagarPostos()
        })
    }
}
