package com.uso.combustivel.ui

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.uso.combustivel.dominio.LinhaOcr
import com.uso.combustivel.dominio.reconstruirLinhas
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/** Lê a foto de um cupom no próprio celular (ML Kit): o texto impresso e o QR code. Nada sai do aparelho. */
object LeitorDeCupom {

    /** [texto] é o texto com as colunas juntas por linha; [bruto] é o texto na ordem original do OCR; [qr] é o conteúdo do QR code. */
    class Leitura(val texto: String, val bruto: String, val qr: String?)

    suspend fun ler(contexto: Context, imagem: Uri): Leitura {
        val entrada = InputImage.fromFilePath(contexto, imagem)
        val reconhecedor = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val leitorQr = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build(),
        )
        try {
            val reconhecido = reconhecedor.process(entrada).await()
            val pedacos = reconhecido.textBlocks.flatMap { it.lines }.mapNotNull { linha ->
                linha.boundingBox?.let { LinhaOcr(linha.text, it.left, it.top, it.right, it.bottom) }
            }
            val montado = if (pedacos.isNotEmpty()) reconstruirLinhas(pedacos) else reconhecido.text
            val qr = try {
                leitorQr.process(entrada).await().firstNotNullOfOrNull { it.rawValue }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            return Leitura(montado, reconhecido.text, qr)
        } finally {
            reconhecedor.close()
            leitorQr.close()
        }
    }
}
