package com.example.ai

import androidx.compose.runtime.Immutable

@Immutable
data class RecommendedHfModel(
    val id: String,
    val name: String,
    val repoId: String,
    val fileName: String,
    val sizeLabel: String,
    val minRamGb: Int,
    val turkishRating: Int, // 1..5 stars
    val requiresHfLicense: Boolean,
    val repoUrl: String,
    val directDownloadUrl: String?,
    val summaryTr: String,
    val summaryEn: String,
    val badgeTr: String,
    val badgeEn: String
)

/**
 * Curated Hugging Face LiteRT-LM (.litertlm) and MediaPipe (.task) on-device LLMs
 * ranked for Turkish understanding and structured JSON extraction on Android devices.
 */
object HuggingFaceModelCatalog {

    val MODELS: List<RecommendedHfModel> = listOf(
        RecommendedHfModel(
            id = "qwen25_15b_q8_litertlm",
            name = "Qwen 2.5 1.5B Instruct (.litertlm)",
            repoId = "litert-community/Qwen2.5-1.5B-Instruct",
            fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            sizeLabel = "~1.6 GB",
            minRamGb = 6,
            turkishRating = 5,
            requiresHfLicense = false,
            repoUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/tree/main",
            directDownloadUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            summaryTr = "Türkçe dil bilgisi, TL/döviz tutarları ve katı JSON üretimi için en dengeli açık LiteRT-LM modeli. HF girişi veya lisans onayı gerektirmez — tek dokunuşla indirilir.",
            summaryEn = "Best all-round open LiteRT-LM model for Turkish grammar, TRY/FX amounts, and reliable JSON output. No Hugging Face login or license gate — 1-tap direct download.",
            badgeTr = "Önerilen · LiteRT-LM · Açık",
            badgeEn = "Recommended · LiteRT-LM · Open"
        ),
        RecommendedHfModel(
            id = "qwen25_15b_q8_task",
            name = "Qwen 2.5 1.5B Instruct (.task · 1280 ctx)",
            repoId = "litert-community/Qwen2.5-1.5B-Instruct",
            fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            sizeLabel = "~1.6 GB",
            minRamGb = 6,
            turkishRating = 5,
            requiresHfLicense = false,
            repoUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/tree/main",
            directDownloadUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            summaryTr = "Aynı Qwen 2.5 1.5B modelinin klasik MediaPipe (.task) sürümü. Açık indirme, lisans gerektirmez.",
            summaryEn = "Classic MediaPipe (.task) build of Qwen 2.5 1.5B Instruct. Open direct download, no license required.",
            badgeTr = "MediaPipe .task · Açık",
            badgeEn = "MediaPipe .task · Open"
        ),
        RecommendedHfModel(
            id = "gemma3_1b_int4_litertlm",
            name = "Gemma 3 1B IT (int4 .litertlm)",
            repoId = "litert-community/Gemma3-1B-IT",
            fileName = "gemma3-1b-it-int4.litertlm",
            sizeLabel = "~555 MB",
            minRamGb = 4,
            turkishRating = 4,
            requiresHfLicense = true,
            repoUrl = "https://huggingface.co/litert-community/Gemma3-1B-IT/tree/main",
            directDownloadUrl = "https://huggingface.co/litert-community/Gemma3-1B-IT/resolve/main/gemma3-1b-it-int4.litertlm",
            summaryTr = "140+ dil (geniş Türkçe sözlük) destekli çok hafif ve hızlı Google LiteRT-LM modeli. İndirmeden önce Hugging Face'te Google Gemma lisansını onaylamanız gerekir.",
            summaryEn = "Ultra-light & fast Google LiteRT-LM model supporting 140+ languages including Turkish (256k vocab). Accept Google Gemma license on Hugging Face before downloading.",
            badgeTr = "En Hızlı · 555 MB · Lisanslı",
            badgeEn = "Fastest · 555 MB · Gated"
        ),
        RecommendedHfModel(
            id = "qwen25_3b",
            name = "Qwen 2.5 3B Instruct (.litertlm / .task)",
            repoId = "litert-community/Qwen2.5-3B-Instruct",
            fileName = "Qwen2.5-3B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            sizeLabel = "~2.9 GB",
            minRamGb = 8,
            turkishRating = 5,
            requiresHfLicense = false,
            repoUrl = "https://huggingface.co/litert-community/Qwen2.5-3B-Instruct/tree/main",
            directDownloadUrl = null, // Users pick exact variant matching their phone RAM from repo
            summaryTr = "Karmaşık Türkçe cümleler ve tek nefeste çoklu harcama ayrıştırma için en yüksek doğruluk. 8 GB+ RAM telefonlar için önerilir.",
            summaryEn = "Highest Turkish reasoning accuracy for complex sentences and multi-transaction voice memos. Recommended for 8 GB+ RAM devices.",
            badgeTr = "En Yüksek Türkçe Zekası",
            badgeEn = "Best Turkish Accuracy"
        ),
        RecommendedHfModel(
            id = "gemma3n_e2b",
            name = "Gemma 3n E2B IT (int4 .litertlm)",
            repoId = "google/gemma-3n-E2B-it-litert-preview",
            fileName = "gemma-3n-E2B-it-int4.litertlm",
            sizeLabel = "~3.1 GB",
            minRamGb = 8,
            turkishRating = 5,
            requiresHfLicense = true,
            repoUrl = "https://huggingface.co/google/gemma-3n-E2B-it-litert-preview/tree/main",
            directDownloadUrl = null,
            summaryTr = "Google'ın yeni nesil mobil öncelikli çok dilli modeli. Güçlü Türkçe anlama; HF hesabınızda Gemma lisans onayı gerektirir.",
            summaryEn = "Google's next-gen mobile-first multilingual model with strong Turkish comprehension. Requires accepting the Gemma license on Hugging Face.",
            badgeTr = "Yeni Nesil · Lisanslı",
            badgeEn = "Next-Gen · Gated"
        ),
        RecommendedHfModel(
            id = "qwen25_05b",
            name = "Qwen 2.5 0.5B Instruct (Lite)",
            repoId = "litert-community/Qwen2.5-0.5B-Instruct",
            fileName = "Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            sizeLabel = "~530 MB",
            minRamGb = 4,
            turkishRating = 3,
            requiresHfLicense = false,
            repoUrl = "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/tree/main",
            directDownloadUrl = null,
            summaryTr = "Düşük RAM'li eski Android cihazlar için ultra hafif açık Qwen 2.5 modeli. Basit harcamaları hızlıca sınıflandırır.",
            summaryEn = "Ultra-lightweight open Qwen 2.5 variant for 4 GB RAM devices. Fast startup for simple expenses.",
            badgeTr = "Hafif · Eski Cihazlar",
            badgeEn = "Lite · Low RAM"
        )
    )
}
