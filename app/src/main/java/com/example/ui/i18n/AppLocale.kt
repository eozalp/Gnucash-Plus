package com.example.ui.i18n

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.model.AccountType
import com.example.model.RecurrenceFrequency
import java.util.Locale

enum class AppLanguage(val code: String, val bcp47: String, val nativeLabel: String, val locale: Locale) {
    TURKISH("tr", "tr-TR", "Türkçe (Türkiye)", Locale("tr", "TR")),
    ENGLISH("en", "en-US", "English", Locale.US);

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: TURKISH
    }
}

/**
 * Implemented as an interface (rather than a single data class constructor)
 * to avoid the Android DEX 255-parameter constructor bytecode limit.
 */
@Immutable
interface AppStrings {
    val language: AppLanguage
    // Bottom Navigation & Screen Titles
    val appTitle: String
    val navVoiceAi: String
    val navAccounts: String
    val navLedger: String
    val navReports: String
    val navSettings: String
    val titleVoiceAi: String
    val titleAccounts: String
    val titleLedger: String
    val titleReports: String
    val titleScheduled: String
    val titleSettings: String

    // Voice AI & Local LLM
    val llmStatusNoModel: String
    val llmStatusImporting: String
    val llmStatusSleeping: String
    val llmStatusWakingUp: String
    val llmStatusProcessing: String
    val llmStatusError: String
    val llmImportButton: String
    val llmReplaceModelButton: String
    val llmRemoveModelButton: String
    val llmNoModelHint: String
    val llmWakeAndProcess: String
    val llmPutToSleep: String
    val llmSleepingSubtext: String
    val llmLoadedBackend: String
    val micTapToSpeak: String
    val micHoldToSpeak: String
    val micReleaseToSave: String
    val micSaving: String
    val micSavedToast: String
    val micSlideCancelHint: String
    val micListening: String
    val micStop: String
    val micPermissionNeeded: String
    val micUnavailable: String
    val quickNotePlaceholder: String
    val addNoteButton: String
    val typeInsteadLabel: String
    val dailyVoiceQueueHeader: String
    val pendingCountFormat: String
    val emptyVoiceQueueTitle: String
    val emptyVoiceQueueSubtitle: String
    val confirmWidgetsHeader: String
    val acceptAll: String
    val denyAll: String
    val acceptSelected: String
    val denySelected: String
    val accept: String
    val deny: String
    val editInline: String
    val doneEditing: String
    val originalVoiceLabel: String
    val aiReasoningLabel: String
    val confidenceLabel: String
    val fromAccountLabel: String
    val toAccountLabel: String
    val amountLabel: String
    val currencyLabel: String
    val titlePayeeLabel: String
    val memoNoteLabel: String
    val noProposalsHint: String
    val clearProcessedMemos: String
    val statusPending: String
    val statusProcessed: String
    val statusFailed: String

    // Accounts
    val searchAccountsPlaceholder: String
    val netWorthHeader: String
    val totalAssets: String
    val totalLiabilities: String
    val chartOfAccountsHeader: String
    val addAccount: String
    val editAccount: String
    val newAccount: String
    val accountNameRequired: String
    val accountTypeLabel: String
    val parentAccountLabel: String
    val topLevelNoParent: String
    val accountCurrencyLabel: String
    val accountColorAccent: String
    val placeholderAccount: String
    val placeholderAccountDesc: String
    val descriptionOptional: String
    val createAccount: String
    val update: String
    val cancel: String
    val delete: String
    val close: String
    val directBalancePrefix: String
    val baseEquivalentPrefix: String

    // Account Register & Ledger
    val ledgerTabTransactions: String
    val ledgerTabScheduled: String
    val ledgerRegisterSubtitle: String
    val currentBalanceHeader: String
    val transactionsRegisterHeader: String
    val entriesCountSuffix: String
    val noTransactionsInAccount: String
    val tapPlusToRecord: String
    val deleteAccountTitle: String
    val deleteAccountConfirm: String
    val searchTransactionsPlaceholder: String
    val transactionsStreamHeader: String
    val recordsCountSuffix: String
    val noTransactionsFound: String
    val balancedLabel: String
    val unbalancedLabel: String
    val doubleEntrySplitsHeader: String
    val deleteTransactionTitle: String
    val deleteTransactionConfirm: String
    val newTransactionTitle: String
    val transferMode: String
    val multiSplitMode: String
    val calcButton: String
    val doubleEntryAccountsTitle: String
    val fromCreditLabel: String
    val toDebitLabel: String
    val addSplit: String
    val debitChip: String
    val creditChip: String
    val balancedLedgerStatus: String
    val unbalancedLedgerPrefix: String
    val txnNumberOptional: String
    val recordTransaction: String
    val conversionPreviewPrefix: String

    // Reports
    val periodThisMonth: String
    val periodLastMonth: String
    val periodThisYear: String
    val periodAllTime: String
    val netCashFlowHeader: String
    val totalIncome: String
    val totalExpenses: String
    val expensesBreakdownHeader: String
    val noExpensesInPeriod: String
    val totalLabel: String
    val monthlyComparisonHeader: String
    val incomeLabel: String
    val expensesLabel: String
    val balanceSheetSnapshotHeader: String
    val netWorthFormula: String
    val allConvertedToPrefix: String

    // Scheduled
    val automatedLedgerTitle: String
    val automatedLedgerSubtitle: String
    val activeSchedulesHeader: String
    val tasksCountSuffix: String
    val noSchedulesTitle: String
    val noSchedulesSubtitle: String
    val executeNow: String
    val nextExecutionPrefix: String
    val newScheduleTitle: String
    val scheduleTitleLabel: String
    val recurrenceFrequencyLabel: String
    val createSchedule: String

    // Settings & Currencies
    val preferencesHeader: String
    val languageLabel: String
    val baseCurrencyLabel: String
    val exchangeRatesHeader: String
    val exchangeRatesSubtitle: String
    val editRatesButton: String
    val saveRatesButton: String
    val localLlmSectionHeader: String
    val securityHeader: String
    val passcodeProtection: String
    val pinActiveDesc: String
    val pinInactiveDesc: String
    val dataBackupHeader: String
    val exportLedgerTitle: String
    val exportLedgerDesc: String
    val exportButton: String
    val resetLedgerTitle: String
    val resetLedgerDesc: String
    val resetButton: String
    val aboutTitle: String
    val aboutBody: String
    val copyToClipboard: String
    val copiedToast: String
    val pinPrompt: String
    val pinIncorrect: String
    val setPinTitle: String
    val setPinDesc: String
    val savePin: String
    val resetConfirmTitle: String
    val resetConfirmBody: String
    val resetToast: String

    // GnuCash Import & Hugging Face Catalog
    val importLedgerTitle: String
    val importLedgerDesc: String
    val importButton: String
    val importModeTitle: String
    val importModeReplace: String
    val importModeReplaceDesc: String
    val importModeMerge: String
    val importModeMergeDesc: String
    val importingLedger: String
    val importSuccessTitle: String
    val importFailedTitle: String
    val hfModelsButton: String
    val hfCatalogTitle: String
    val hfCatalogSubtitle: String
    val hfDirectDownload: String
    val hfOpenBrowser: String
    val hfTokenLabel: String
    val hfTokenHint: String
    val hfLicenseHint: String
    val hfTurkishQuality: String
    val hfMinRamSuffix: String
    val hfCancelDownload: String
    val hfTokenSavedBadge: String
    val hfTokenSaveButton: String
    val hfTokenClearButton: String
    val hfTokenInfoBanner: String
    val hfCustomUrlToggle: String
    val hfCustomUrlLabel: String
    val hfCustomUrlPlaceholder: String
    val hfCustomUrlDownloadButton: String

    // Diagnostics & Debug Log
    val debugLogSectionHeader: String
    val debugLogTitle: String
    val debugLogDesc: String
    val debugLogCopyButton: String
    val debugLogViewButton: String
    val debugLogClearButton: String
    val debugLogCopiedToast: String
    val debugLogClearedToast: String
    val debugLogEventsSuffix: String

    // Streaming Import / Export Progress & File Save
    val importPhaseReading: String
    val importPhaseParsing: String
    val importPhaseSaving: String
    val exportPhaseLoading: String
    val exportPhaseWriting: String
    val exportPhaseFinalizing: String
    val exportSaveToFileButton: String
    val exportSuccessTitle: String
    val exportFailedTitle: String
    val exportPreviewTruncatedNote: String
    val durationLabel: String
    val fileSizeLabel: String

    // Dynamic Rich Reports
    val periodLast3Months: String
    val periodLast6Months: String
    val periodLast12Months: String
    val periodCustom: String
    val customRangeDialogTitle: String
    val customRangeStartPlaceholder: String
    val customRangeEndPlaceholder: String
    val customRangeApplyButton: String
    val customRangeEditHint: String
    val daysSuffix: String
    val presetLast7Days: String
    val presetLast14Days: String
    val presetLast30Days: String
    val presetLastYear: String
    val reportTabOverview: String
    val reportTabCategories: String
    val reportTabAccounts: String
    val reportTabCurrencies: String
    val savingsRateLabel: String
    val dailyAvgSpendLabel: String
    val txnCountLabel: String
    val netWorthTrendTitle: String
    val assetsLineLabel: String
    val liabilitiesLineLabel: String
    val netWorthLineLabel: String
    val netTrendLabel: String
    val touchChartHint: String
    val categoryModeExpenses: String
    val categoryModeIncome: String
    val topTransactionsHeader: String
    val openRegisterButton: String
    val accountInspectorTitle: String
    val selectAccountPrompt: String
    val periodStartLabel: String
    val periodEndLabel: String
    val periodChangeLabel: String
    val inflowLabel: String
    val outflowLabel: String
    val minMaxLabel: String
    val topAccountMoversHeader: String
    val currencyAllocationTitle: String
    val debtToAssetRatioLabel: String
    val noDataInPeriod: String
    val noAccountActivityInPeriod: String

    // Hybrid Router, Giant Wake Policy & Memory
    val titleAiDiagnostics: String
    val aiDiagnosticsNavTitle: String
    val aiDiagnosticsNavDesc: String
    val hybridBrainHeader: String
    val fastBrainBadge: String
    val learnedMemoryBadgePrefix: String
    val giantWakePolicyTitle: String
    val giantWakeManualLabel: String
    val giantWakeManualDesc: String
    val giantWakeAutoLabel: String
    val giantWakeAutoDesc: String
    val giantWakeRulesTitle: String
    val giantWakeRulesBody: String
    val autoRecordTitle: String
    val autoRecordDesc: String
    val autoRecordedBannerPrefix: String
    val undoButton: String
    val learnedMemoryTitle: String
    val learnedMemoryDesc: String
    val clearMemoryButton: String
    val memoryClearedToast: String
    val waitingForGiantBadge: String

    // Live FX & Historical Snapshots
    val updateLiveRatesButton: String
    val updatingLiveRatesLabel: String
    val historicalFxActiveBadge: String

    // Incremental Sync Export
    val exportScopeFull: String
    val exportScopeIncremental: String
    val exportNoNewTxnsHint: String

    // Ledger Pagination & Account Search Filters
    val loadMoreTransactions: String
    val showingRecordsFormat: String
    val fastBrainToggleTitle: String
    val fastBrainToggleDesc: String
    val fastBrainDisabledBadge: String
    val filterAllTypes: String
    val filterByAccountButton: String
    val noMatchingAccounts: String
    val clearFiltersButton: String
    val filterCategoriesPlaceholder: String
    val flowOutShort: String
    val flowInShort: String

    fun accountTypeName(type: AccountType): String = when (language) {
        AppLanguage.TURKISH -> when (type) {
            AccountType.ASSET -> "Varlıklar"
            AccountType.LIABILITY -> "Borçlar"
            AccountType.INCOME -> "Gelirler"
            AccountType.EXPENSE -> "Giderler"
            AccountType.EQUITY -> "Özkaynak"
        }
        AppLanguage.ENGLISH -> when (type) {
            AccountType.ASSET -> "Assets"
            AccountType.LIABILITY -> "Liabilities"
            AccountType.INCOME -> "Income"
            AccountType.EXPENSE -> "Expenses"
            AccountType.EQUITY -> "Equity"
        }
    }

    fun frequencyName(freq: RecurrenceFrequency): String = when (language) {
        AppLanguage.TURKISH -> when (freq) {
            RecurrenceFrequency.DAILY -> "Günlük"
            RecurrenceFrequency.WEEKLY -> "Haftalık"
            RecurrenceFrequency.BIWEEKLY -> "İki Haftalık"
            RecurrenceFrequency.MONTHLY -> "Aylık"
            RecurrenceFrequency.YEARLY -> "Yıllık"
        }
        AppLanguage.ENGLISH -> freq.displayName
    }
}

@Immutable
object TurkishStrings : AppStrings {
    override val language = AppLanguage.TURKISH
    override val appTitle = "GnuCash Pocket Plus"
    override val navVoiceAi = "Akıllı Giriş"
    override val navAccounts = "Hesaplar"
    override val navLedger = "Defter"
    override val navReports = "Raporlar"
    override val navSettings = "Ayarlar"
    override val titleVoiceAi = "Akıllı Giriş"
    override val titleAccounts = "Hesap Planı"
    override val titleLedger = "İşlem Defteri"
    override val titleReports = "Finansal Raporlar"
    override val titleScheduled = "Planlı İşlemler"
    override val titleSettings = "Ayarlar"

    override val llmStatusNoModel = "Yerel LLM İçe Aktarılmadı"
    override val llmStatusImporting = "Model İçe Aktarılıyor..."
    override val llmStatusSleeping = "AI Uyku Modunda (0 MB RAM)"
    override val llmStatusWakingUp = "Yerel LLM Uyanıyor..."
    override val llmStatusProcessing = "Ses Kayıtları İşleniyor..."
    override val llmStatusError = "LLM Hatası"
    override val llmImportButton = "Dosyadan LLM Modeli İçe Aktar"
    override val llmReplaceModelButton = "Modeli Değiştir"
    override val llmRemoveModelButton = "Modeli Sil"
    override val llmNoModelHint = "Cihazınızdaki .litertlm, .task veya .bin uzantılı yerel LLM modelini (örn. Qwen 2.5 1.5B veya Gemma 3 1B) bir kez içe aktarın. Gün boyu konuşun, gün sonunda AI uyansın ve onay kartları oluştursun."
    override val llmWakeAndProcess = "AI'yı Uyandır ve İşle"
    override val llmPutToSleep = "AI'yı Uyut"
    override val llmSleepingSubtext = "Model diskte hazır. Çalıştırılana kadar RAM ve pil tüketmez."
    override val llmLoadedBackend = "Motor"
    override val micTapToSpeak = "Konuşmak için basılı tutun"
    override val micHoldToSpeak = "Basılı Tut · Konuş · Bırak"
    override val micReleaseToSave = "Bıraktığınızda Kaydedilir ✓"
    override val micSaving = "Kaydediliyor..."
    override val micSavedToast = "Ses notu eklendi ✓"
    override val micSlideCancelHint = "İptal için parmağınızı yukarı kaydırın"
    override val micListening = "Dinleniyor... Konuşun"
    override val micStop = "Bitir"
    override val micPermissionNeeded = "Ses kaydı için mikrofon izni gerekli"
    override val micUnavailable = "Bu cihazda konuşma tanıma servisi bulunamadı. Klavye simgesinden yazabilirsiniz."
    override val quickNotePlaceholder = "@nakit 3*150 market veya nakit -> yemek 450"
    override val addNoteButton = "Çözümle"
    override val typeInsteadLabel = "Yaz"
    override val dailyVoiceQueueHeader = "SON GİRİŞLER"
    override val pendingCountFormat = "%d bekliyor"
    override val emptyVoiceQueueTitle = "Hızlı Kısayol & Satır İçi Hesap"
    override val emptyVoiceQueueSubtitle = "Aşağıdaki operatörlerle (@, ->, #, +, >) veya hesap makinesiyle anında tek/çoklu kayıt oluşturun."
    override val confirmWidgetsHeader = "ONAY BEKLEYEN İŞLEMLER"
    override val acceptAll = "Tümünü Onayla"
    override val denyAll = "Tümünü Reddet"
    override val acceptSelected = "Seçilenleri Onayla"
    override val denySelected = "Seçilenleri Reddet"
    override val accept = "Onayla"
    override val deny = "Reddet"
    override val editInline = "Düzenle"
    override val doneEditing = "Tamam"
    override val originalVoiceLabel = "Giriş:"
    override val aiReasoningLabel = "Eşleşme:"
    override val confidenceLabel = "Güven"
    override val fromAccountLabel = "Nereden (Paranın Çıktığı Hesap)"
    override val toAccountLabel = "Nereye (Paranın Gittiği Hesap)"
    override val amountLabel = "Tutar"
    override val currencyLabel = "Para Birimi"
    override val titlePayeeLabel = "Açıklama / İşyeri"
    override val memoNoteLabel = "Not / Detay"
    override val noProposalsHint = "Örnek: @nakit 700 yüzük + 800 kolye veya '1000 market yarısı kart kalanı nakit'"
    override val clearProcessedMemos = "İşlenenleri Temizle"
    override val statusPending = "Bekliyor"
    override val statusProcessed = "İşlendi"
    override val statusFailed = "Hata"

    override val searchAccountsPlaceholder = "Hesap planında ara..."
    override val netWorthHeader = "NET VARLIK (ÖZKAYNAK)"
    override val totalAssets = "Toplam Varlıklar"
    override val totalLiabilities = "Toplam Borçlar"
    override val chartOfAccountsHeader = "HESAP PLANI"
    override val addAccount = "Hesap Ekle"
    override val editAccount = "Hesabı Düzenle"
    override val newAccount = "Yeni Hesap"
    override val accountNameRequired = "Hesap Adı *"
    override val accountTypeLabel = "Hesap Türü"
    override val parentAccountLabel = "Üst Hesap (Hiyerarşi)"
    override val topLevelNoParent = "Üst Düzey (Kök)"
    override val accountCurrencyLabel = "Hesap Para Birimi"
    override val accountColorAccent = "Hesap Rengi"
    override val placeholderAccount = "Grup / Yer Tutucu Hesap"
    override val placeholderAccountDesc = "Sadece alt hesapları gruplamak için kullanılır; doğrudan işlem almaz."
    override val descriptionOptional = "Açıklama (isteğe bağlı)"
    override val createAccount = "Hesap Oluştur"
    override val update = "Güncelle"
    override val cancel = "İptal"
    override val delete = "Sil"
    override val close = "Kapat"
    override val directBalancePrefix = "Doğrudan:"
    override val baseEquivalentPrefix = "Karşılık:"

    override val ledgerTabTransactions = "İşlemler"
    override val ledgerTabScheduled = "Planlı İşlemler"
    override val ledgerRegisterSubtitle = "Hesap Hareketleri"
    override val currentBalanceHeader = "GÜNCEL BAKİYE"
    override val transactionsRegisterHeader = "İŞLEM HAREKETLERİ"
    override val entriesCountSuffix = "kayıt"
    override val noTransactionsInAccount = "Bu hesapta henüz işlem yok"
    override val tapPlusToRecord = "İlk işlemi kaydetmek için + butonuna dokunun."
    override val deleteAccountTitle = "Hesabı Sil"
    override val deleteAccountConfirm = "hesabını silmek istediğinize emin misiniz? İlgili tüm kayıtlar silinecektir."
    override val searchTransactionsPlaceholder = "İşlem, not veya işyeri ara..."
    override val transactionsStreamHeader = "İŞLEM AKIŞI"
    override val recordsCountSuffix = "kayıt"
    override val noTransactionsFound = "İşlem bulunamadı"
    override val balancedLabel = "Dengeli"
    override val unbalancedLabel = "Dengesiz"
    override val doubleEntrySplitsHeader = "PARA AKIŞI (HESAPLAR)"
    override val deleteTransactionTitle = "İşlemi Sil"
    override val deleteTransactionConfirm = "işlemini silmek istediğinize emin misiniz?"
    override val newTransactionTitle = "Yeni İşlem"
    override val transferMode = "Transfer Modu"
    override val multiSplitMode = "Çoklu Bölme"
    override val calcButton = "Hesap"
    override val doubleEntryAccountsTitle = "Para Akışı (Nereden → Nereye)"
    override val fromCreditLabel = "Nereden (Paranın Çıktığı Hesap)"
    override val toDebitLabel = "Nereye (Paranın Gittiği Hesap)"
    override val addSplit = "Bölme Ekle"
    override val debitChip = "Giriş (→)"
    override val creditChip = "Çıkış (←)"
    override val balancedLedgerStatus = "Akış Dengeli (Çıkış = Giriş)"
    override val unbalancedLedgerPrefix = "Dengesiz Fark:"
    override val txnNumberOptional = "Fiş / Dekont No (isteğe bağlı)"
    override val recordTransaction = "İşlemi Kaydet"
    override val conversionPreviewPrefix = "Dönüşüm:"

    override val periodThisMonth = "Bu Ay"
    override val periodLastMonth = "Geçen Ay"
    override val periodThisYear = "Bu Yıl"
    override val periodAllTime = "Tümü"
    override val netCashFlowHeader = "NET NAKİT AKIŞI"
    override val totalIncome = "Toplam Gelir"
    override val totalExpenses = "Toplam Gider"
    override val expensesBreakdownHeader = "GİDER DAĞILIMI"
    override val noExpensesInPeriod = "Bu dönemde kayıtlı gider yok"
    override val totalLabel = "Toplam"
    override val monthlyComparisonHeader = "AYLIK GELİR / GİDER KARŞILAŞTIRMASI"
    override val incomeLabel = "Gelir"
    override val expensesLabel = "Gider"
    override val balanceSheetSnapshotHeader = "BİLANÇO ÖZETİ"
    override val netWorthFormula = "Net Varlık (Varlıklar - Borçlar)"
    override val allConvertedToPrefix = "Tüm hesaplar ana para birimine çevrildi:"

    override val automatedLedgerTitle = "Otomatik ve Tekrarlayan İşlemler"
    override val automatedLedgerSubtitle = "Planlı işlemler maaş, kira ve abonelik gibi düzenli kayıtları tek dokunuşla oluşturur."
    override val activeSchedulesHeader = "AKTİF PLANLAR"
    override val tasksCountSuffix = "plan"
    override val noSchedulesTitle = "Henüz planlı işlem yok"
    override val noSchedulesSubtitle = "Yeni bir düzenli işlem eklemek için + butonuna dokunun."
    override val executeNow = "Şimdi Çalıştır"
    override val nextExecutionPrefix = "Sonraki Tarih:"
    override val newScheduleTitle = "Yeni Planlı İşlem"
    override val scheduleTitleLabel = "Plan Başlığı *"
    override val recurrenceFrequencyLabel = "Tekrar Sıklığı"
    override val createSchedule = "Plan Oluştur"

    override val preferencesHeader = "BÖLGE, DİL VE PARA BİRİMİ"
    override val languageLabel = "Uygulama Dili"
    override val baseCurrencyLabel = "Ana Para Birimi (Raporlama)"
    override val exchangeRatesHeader = "DÖVİZ KURLARI (1 BİRİM = TRY)"
    override val exchangeRatesSubtitle = "Çoklu para birimi hesap özetleri ve döviz transferleri için kullanılır."
    override val editRatesButton = "Kurları Düzenle"
    override val saveRatesButton = "Kurları Kaydet"
    override val localLlmSectionHeader = "YEREL AI (OFFLINE LLM)"
    override val securityHeader = "GÜVENLİK VE GİZLİLİK"
    override val passcodeProtection = "PIN Koruması"
    override val pinActiveDesc = "Açılışta 4 haneli PIN sorulur"
    override val pinInactiveDesc = "Finansal verilerinizi 4 haneli PIN ile koruyun"
    override val dataBackupHeader = "VERİ VE DIŞA AKTARIM"
    override val exportLedgerTitle = "Defteri Dışa Aktar"
    override val exportLedgerDesc = "GnuCash XML, QIF veya CSV formatında dışa aktar"
    override val exportButton = "Dışa Aktar"
    override val resetLedgerTitle = "Örnek Defteri Sıfırla"
    override val resetLedgerDesc = "Türkiye (TRY + USD/EUR) varsayılan hesap planını yükle"
    override val resetButton = "Sıfırla"
    override val aboutTitle = "GnuCash Pocket Plus Hakkında"
    override val aboutBody = "Çift taraflı muhasebe, çoklu para birimi, Türkçe/İngilizce destek, satır içi hesap makinesi ve 0ms akıllı yazım sözdizimi sunan GnuCash uyumlu mobil defter."
    override val copyToClipboard = "Panoya Kopyala"
    override val copiedToast = "panoya kopyalandı!"
    override val pinPrompt = "Defterinize erişmek için 4 haneli PIN girin"
    override val pinIncorrect = "Hatalı PIN. Tekrar deneyin."
    override val setPinTitle = "4 Haneli PIN Belirle"
    override val setPinDesc = "Defterinizi korumak için 4 haneli sayısal PIN girin."
    override val savePin = "PIN Kaydet"
    override val resetConfirmTitle = "Defter Varsayılana Sıfırlansın mı?"
    override val resetConfirmBody = "Mevcut tüm işlemler silinecek ve Türkiye varsayılan çoklu para birimli hesap planı yüklenecektir."
    override val resetToast = "Varsayılan Türkiye hesap planı yüklendi"

    override val importLedgerTitle = "GnuCash Dosyası İçe Aktar"
    override val importLedgerDesc = ".gnucash (GZIP/XML), .xml, .qif veya .csv dışa aktarım dosyasını yükle"
    override val importButton = "İçe Aktar"
    override val importModeTitle = "İçe Aktarma Yöntemi"
    override val importModeReplace = "Mevcut Defteri Değiştir (Önerilen)"
    override val importModeReplaceDesc = "Mevcut hesap ve işlemleri temizler, içe aktarılan GnuCash dosyasını yükler."
    override val importModeMerge = "Mevcut Defterle Birleştir"
    override val importModeMergeDesc = "İçe aktarılan hesap ve işlemleri mevcut defterinizin üzerine ekler."
    override val importingLedger = "GnuCash dosyası okunuyor ve içe aktarılıyor..."
    override val importSuccessTitle = "İçe Aktarma Tamamlandı"
    override val importFailedTitle = "İçe Aktarma Hatası"
    override val hfModelsButton = "Hugging Face Modelleri (TR)"
    override val hfCatalogTitle = "Hugging Face Yerel LLM İndirmeleri"
    override val hfCatalogSubtitle = "Türkçe anlama ve GnuCash JSON çıktısı için seçilmiş LiteRT-LM (.litertlm) ve MediaPipe (.task) modelleri. İndirdikten sonra tamamen çevrimdışı çalışır."
    override val hfDirectDownload = "Uygulamaya İndir"
    override val hfOpenBrowser = "Hugging Face'te Aç"
    override val hfTokenLabel = "HF Erişim Anahtarı (İsteğe Bağlı · Sadece Gemma için)"
    override val hfTokenHint = "hf_... (Açık Qwen modelleri için boş bırakın)"
    override val hfLicenseHint = "Lisanslı model: Önce Hugging Face'te lisansı onaylayın veya tarayıcıdan indirip dosyadan seçin."
    override val hfTurkishQuality = "Türkçe"
    override val hfMinRamSuffix = "GB+ RAM"
    override val hfCancelDownload = "İndirmeyi İptal Et"
    override val hfTokenSavedBadge = "API Anahtarı Kayıtlı ✓"
    override val hfTokenSaveButton = "Kaydet"
    override val hfTokenClearButton = "Temizle"
    override val hfTokenInfoBanner = "Hugging Face Read API Anahtarınız (hf_...) sadece bu cihazda saklanır; lisanslı (Gemma vb.) veya özel repo modellerini tek dokunuşla indirmenizi sağlar."
    override val hfCustomUrlToggle = "Özel URL + API Anahtarı ile Doğrudan İndir"
    override val hfCustomUrlLabel = "Hugging Face Dosya URL veya repo/dosya"
    override val hfCustomUrlPlaceholder = "https://huggingface.co/.../resolve/main/model.litertlm"
    override val hfCustomUrlDownloadButton = "URL'den Doğrudan İndir"

    override val debugLogSectionHeader = "TANILAMA VE DEBUG LOG"
    override val debugLogTitle = "Debug Log (Hata Ayıklama)"
    override val debugLogDesc = "Cihaz özellikleri, yerel AI motoru, model dosya başlığı ve indirme/yükleme hatalarını kaydeder. Tek dokunuşla kopyalayıp paylaşabilirsiniz."
    override val debugLogCopyButton = "Logu Kopyala"
    override val debugLogViewButton = "Görüntüle"
    override val debugLogClearButton = "Temizle"
    override val debugLogCopiedToast = "Debug log panoya kopyalandı!"
    override val debugLogClearedToast = "Debug log temizlendi"
    override val debugLogEventsSuffix = "kayıt"

    override val importPhaseReading = "Dosya okunuyor ve açılıyor..."
    override val importPhaseParsing = "Hesaplar ve işlemler ayrıştırılıyor..."
    override val importPhaseSaving = "Veritabanına yazılıyor..."
    override val exportPhaseLoading = "Defter kayıtları hazırlanıyor..."
    override val exportPhaseWriting = "Dosyaya akışla yazılıyor..."
    override val exportPhaseFinalizing = "Dosya sıkıştırılıyor ve tamamlanıyor..."
    override val exportSaveToFileButton = "Dosyaya Kaydet"
    override val exportSuccessTitle = "Dışa Aktarım Tamamlandı"
    override val exportFailedTitle = "Dışa Aktarım Hatası"
    override val exportPreviewTruncatedNote = "Önizleme hız için ilk 16 KB ile sınırlandırıldı. Tam yedek için 'Dosyaya Kaydet' butonunu kullanın."
    override val durationLabel = "Süre"
    override val fileSizeLabel = "Dosya Boyutu"

    override val periodLast3Months = "3 Ay"
    override val periodLast6Months = "6 Ay"
    override val periodLast12Months = "1 Yıl"
    override val periodCustom = "Özel Aralık"
    override val customRangeDialogTitle = "Özel Tarih Aralığı"
    override val customRangeStartPlaceholder = "Başlangıç"
    override val customRangeEndPlaceholder = "Bitiş"
    override val customRangeApplyButton = "Uygula"
    override val customRangeEditHint = "Değiştir"
    override val daysSuffix = "gün"
    override val presetLast7Days = "Son 7 Gün"
    override val presetLast14Days = "Son 14 Gün"
    override val presetLast30Days = "Son 30 Gün"
    override val presetLastYear = "Geçen Yıl"
    override val reportTabOverview = "Genel"
    override val reportTabCategories = "Kategori"
    override val reportTabAccounts = "Hesaplar"
    override val reportTabCurrencies = "Döviz"
    override val savingsRateLabel = "Tasarruf Oranı"
    override val dailyAvgSpendLabel = "Günlük Ort."
    override val txnCountLabel = "İşlem"
    override val netWorthTrendTitle = "NET VARLIK VE BİLANÇO GELİŞİMİ"
    override val assetsLineLabel = "Varlıklar"
    override val liabilitiesLineLabel = "Borçlar"
    override val netWorthLineLabel = "Net Varlık"
    override val netTrendLabel = "Net Akış"
    override val touchChartHint = "Grafiğe dokunup sürükleyerek detaylı inceleyin"
    override val categoryModeExpenses = "Giderler"
    override val categoryModeIncome = "Gelirler"
    override val topTransactionsHeader = "EN BÜYÜK İŞLEMLER"
    override val openRegisterButton = "Defteri Aç"
    override val accountInspectorTitle = "HESAP BAKİYE ZAMAN SERİSİ"
    override val selectAccountPrompt = "İncelenecek Hesap"
    override val periodStartLabel = "Dönem Başı"
    override val periodEndLabel = "Dönem Sonu"
    override val periodChangeLabel = "Değişim"
    override val inflowLabel = "Giriş (+)"
    override val outflowLabel = "Çıkış (-)"
    override val minMaxLabel = "En Düşük / En Yüksek"
    override val topAccountMoversHeader = "HESAP DEĞİŞİM LİDERLERİ"
    override val currencyAllocationTitle = "PARA BİRİMİ PORTFÖY DAĞILIMI"
    override val debtToAssetRatioLabel = "Borç / Varlık Oranı"
    override val noDataInPeriod = "Seçili dönem için veri bulunamadı"
    override val noAccountActivityInPeriod = "Bu hesapta seçili dönemde hareket yok"

    override val titleAiDiagnostics = "Ayrıştırıcı & Sözdizimi"
    override val aiDiagnosticsNavTitle = "Akıllı Ayrıştırıcı, Sözdizimi & Tanılama"
    override val aiDiagnosticsNavDesc = "TR/EN yazım kuralları, otomatik kayıt, öğrenilen hafıza ve debug log"
    override val hybridBrainHeader = "AKILLI AYRIŞTIRICI (0ms · TR/EN)"
    override val fastBrainBadge = "0ms TR/EN Motoru"
    override val learnedMemoryBadgePrefix = "Öğrenilen:"
    override val giantWakePolicyTitle = "Yazım Sözdizimi"
    override val giantWakeManualLabel = "Akış Oku (-> / <-)"
    override val giantWakeManualDesc = "nakit -> yemek 450 · banka -> mal>yüzük 700"
    override val giantWakeAutoLabel = "Kaynak & Hedef Etiketleri (@ / #)"
    override val giantWakeAutoDesc = "@nakit 700 yüzük + 800 kolye, @banka 600 yemek"
    override val giantWakeRulesTitle = "Nasıl Çalışır?"
    override val giantWakeRulesBody = "Sıfır RAM ve sıfır gecikme ile hem günlük Türkçe/İngilizce konuşmayı hem de hızlı yazım sözdizimini (->, @, #, +, >, //) doğrudan hesap planınızla eşleştirir. Çoklu kalemleri ve bölünmüş ödemeleri otomatik dengeler."
    override val autoRecordTitle = "Yüksek Güvende Anında Kaydet (≥ %90)"
    override val autoRecordDesc = "Tek kalemli net eşleşmelerde (≥ %90 güven) onay beklemeden deftere işler (Tek tıkla Geri Al)."
    override val autoRecordedBannerPrefix = "Anında kaydedildi"
    override val undoButton = "Geri Al"
    override val learnedMemoryTitle = "Öğrenilen İşyeri Hafızası"
    override val learnedMemoryDesc = "Onayladığın her işlem yerel hafızayı eğitir; aynı işyeri veya ürün adını tekrar yazdığında anında eşleşir."
    override val clearMemoryButton = "Hafızayı Temizle"
    override val memoryClearedToast = "Öğrenilen işyeri hafızası temizlendi"
    override val waitingForGiantBadge = "Bekliyor"

    override val updateLiveRatesButton = "Canlı Kurları Çek (TCMB)"
    override val updatingLiveRatesLabel = "Kurlar güncelleniyor..."
    override val historicalFxActiveBadge = "Tarihsel Kur Korumalı"

    override val exportScopeFull = "Tüm Defter"
    override val exportScopeIncremental = "Sadece Yeniler (Sync)"
    override val exportNoNewTxnsHint = "Son dışa aktarımdan bu yana yeni işlem yok."

    override val loadMoreTransactions = "Daha Fazla Göster"
    override val showingRecordsFormat = "%d / %d kayıt gösteriliyor"
    override val fastBrainToggleTitle = "Hızlı Beyin (Kural Motoru)"
    override val fastBrainToggleDesc = "Açıkken basit notları LLM uyanmadan anında işler. Kapatırsan tüm notlar doğrudan Yerel LLM'e gider."
    override val fastBrainDisabledBadge = "Sadece Yerel LLM"
    override val filterAllTypes = "Tümü"
    override val filterByAccountButton = "Hesap Filtrele"
    override val noMatchingAccounts = "Eşleşen hesap bulunamadı"
    override val clearFiltersButton = "Filtreyi Temizle"
    override val filterCategoriesPlaceholder = "Kategori veya hesap ara..."
    override val flowOutShort = "Çıkış"
    override val flowInShort = "Hedef"
}

@Immutable
object EnglishStrings : AppStrings {
    override val language = AppLanguage.ENGLISH
    override val appTitle = "GnuCash Pocket Plus"
    override val navVoiceAi = "Smart Entry"
    override val navAccounts = "Accounts"
    override val navLedger = "Ledger"
    override val navReports = "Reports"
    override val navSettings = "Settings"
    override val titleVoiceAi = "Smart Entry"
    override val titleAccounts = "Chart of Accounts"
    override val titleLedger = "Ledger"
    override val titleReports = "Financial Reports"
    override val titleScheduled = "Scheduled Transactions"
    override val titleSettings = "Settings"

    override val llmStatusNoModel = "No Local LLM Imported"
    override val llmStatusImporting = "Importing Model..."
    override val llmStatusSleeping = "AI Sleeping (0 MB RAM)"
    override val llmStatusWakingUp = "Waking Local LLM..."
    override val llmStatusProcessing = "Processing Voice Queue..."
    override val llmStatusError = "LLM Error"
    override val llmImportButton = "Import LLM Model from Filesystem"
    override val llmReplaceModelButton = "Replace Model"
    override val llmRemoveModelButton = "Remove Model"
    override val llmNoModelHint = "Import a local LiteRT-LM (.litertlm) or MediaPipe (.task / .bin) model file once from your device storage. Talk throughout the day, then wake the LLM to generate confirm widgets."
    override val llmWakeAndProcess = "Wake AI & Process Batch"
    override val llmPutToSleep = "Put AI to Sleep"
    override val llmSleepingSubtext = "Model stored on disk. Consumes 0 RAM & battery until woken up."
    override val llmLoadedBackend = "Backend"
    override val micTapToSpeak = "Hold to speak"
    override val micHoldToSpeak = "Hold · Speak · Release"
    override val micReleaseToSave = "Release to Save ✓"
    override val micSaving = "Saving..."
    override val micSavedToast = "Voice memo saved ✓"
    override val micSlideCancelHint = "Slide up to cancel"
    override val micListening = "Listening... Speak now"
    override val micStop = "Done"
    override val micPermissionNeeded = "Microphone permission is required for voice capture"
    override val micUnavailable = "Speech recognition unavailable on this device. Tap the keyboard icon to type."
    override val quickNotePlaceholder = "@cash 3*45 groceries or cash -> food 85$"
    override val addNoteButton = "Parse"
    override val typeInsteadLabel = "Type"
    override val dailyVoiceQueueHeader = "RECENT ENTRIES"
    override val pendingCountFormat = "%d pending"
    override val emptyVoiceQueueTitle = "Fast Shorthand & Inline Math"
    override val emptyVoiceQueueSubtitle = "Use the operator ribbon (@, ->, #, +, >), autocomplete, or built-in calculator keyboard to record single or split entries."
    override val confirmWidgetsHeader = "PENDING CONFIRMATIONS"
    override val acceptAll = "Accept All"
    override val denyAll = "Deny All"
    override val acceptSelected = "Accept Selected"
    override val denySelected = "Deny Selected"
    override val accept = "Accept"
    override val deny = "Deny"
    override val editInline = "Edit"
    override val doneEditing = "Done"
    override val originalVoiceLabel = "Input:"
    override val aiReasoningLabel = "Match:"
    override val confidenceLabel = "Confidence"
    override val fromAccountLabel = "From Account (Money Out)"
    override val toAccountLabel = "To Account (Money In)"
    override val amountLabel = "Amount"
    override val currencyLabel = "Currency"
    override val titlePayeeLabel = "Title / Payee"
    override val memoNoteLabel = "Memo / Note"
    override val noProposalsHint = "Example: @cash 40 groceries + 15 coffee or '1000 dinner 300 cash rest card'"
    override val clearProcessedMemos = "Clear Processed"
    override val statusPending = "Pending"
    override val statusProcessed = "Processed"
    override val statusFailed = "Failed"

    override val searchAccountsPlaceholder = "Search chart of accounts..."
    override val netWorthHeader = "NET WORTH (EQUITY)"
    override val totalAssets = "Total Assets"
    override val totalLiabilities = "Total Liabilities"
    override val chartOfAccountsHeader = "CHART OF ACCOUNTS"
    override val addAccount = "Add Account"
    override val editAccount = "Edit Account"
    override val newAccount = "New Account"
    override val accountNameRequired = "Account Name *"
    override val accountTypeLabel = "Account Type"
    override val parentAccountLabel = "Parent Account (Hierarchy)"
    override val topLevelNoParent = "Top Level (No Parent)"
    override val accountCurrencyLabel = "Account Currency"
    override val accountColorAccent = "Account Color Accent"
    override val placeholderAccount = "Placeholder Account"
    override val placeholderAccountDesc = "Used solely as a folder to group sub-accounts; cannot receive direct transactions."
    override val descriptionOptional = "Description / Notes (optional)"
    override val createAccount = "Create Account"
    override val update = "Update"
    override val cancel = "Cancel"
    override val delete = "Delete"
    override val close = "Close"
    override val directBalancePrefix = "Direct:"
    override val baseEquivalentPrefix = "Equiv:"

    override val ledgerTabTransactions = "Transactions"
    override val ledgerTabScheduled = "Scheduled"
    override val ledgerRegisterSubtitle = "Ledger Register"
    override val currentBalanceHeader = "CURRENT BALANCE"
    override val transactionsRegisterHeader = "TRANSACTIONS REGISTER"
    override val entriesCountSuffix = "entries"
    override val noTransactionsInAccount = "No transactions in this account yet"
    override val tapPlusToRecord = "Tap the + button below to record your first transaction."
    override val deleteAccountTitle = "Delete Account"
    override val deleteAccountConfirm = "account? All associated splits will be removed."
    override val searchTransactionsPlaceholder = "Search transactions, notes, payees..."
    override val transactionsStreamHeader = "TRANSACTIONS STREAM"
    override val recordsCountSuffix = "records"
    override val noTransactionsFound = "No transactions found"
    override val balancedLabel = "Balanced"
    override val unbalancedLabel = "Unbalanced"
    override val doubleEntrySplitsHeader = "ACCOUNT MONEY FLOW"
    override val deleteTransactionTitle = "Delete Transaction"
    override val deleteTransactionConfirm = "Are you sure you want to delete this transaction?"
    override val newTransactionTitle = "New Transaction"
    override val transferMode = "Transfer Mode"
    override val multiSplitMode = "Multi-Split Mode"
    override val calcButton = "Calc"
    override val doubleEntryAccountsTitle = "Money Flow (From → To)"
    override val fromCreditLabel = "From (Money leaves this account)"
    override val toDebitLabel = "To (Money enters this account)"
    override val addSplit = "Add Split"
    override val debitChip = "Inflow (→)"
    override val creditChip = "Outflow (←)"
    override val balancedLedgerStatus = "Balanced Flow (Out = In)"
    override val unbalancedLedgerPrefix = "Unbalanced by:"
    override val txnNumberOptional = "Transaction / Check # (optional)"
    override val recordTransaction = "Record Transaction"
    override val conversionPreviewPrefix = "Conversion:"

    override val periodThisMonth = "This Month"
    override val periodLastMonth = "Last Month"
    override val periodThisYear = "This Year"
    override val periodAllTime = "All Time"
    override val netCashFlowHeader = "NET CASH FLOW"
    override val totalIncome = "Total Income"
    override val totalExpenses = "Total Expenses"
    override val expensesBreakdownHeader = "EXPENSES BREAKDOWN"
    override val noExpensesInPeriod = "No expenses recorded in this period"
    override val totalLabel = "Total"
    override val monthlyComparisonHeader = "MONTHLY INCOME VS EXPENSES"
    override val incomeLabel = "Income"
    override val expensesLabel = "Expenses"
    override val balanceSheetSnapshotHeader = "BALANCE SHEET SNAPSHOT"
    override val netWorthFormula = "Net Worth (Assets - Liabilities)"
    override val allConvertedToPrefix = "All accounts converted to base currency:"

    override val automatedLedgerTitle = "Automated & Recurring Ledger"
    override val automatedLedgerSubtitle = "Scheduled transactions automatically generate recurring bills and income on schedule."
    override val activeSchedulesHeader = "ACTIVE SCHEDULES"
    override val tasksCountSuffix = "tasks"
    override val noSchedulesTitle = "No recurring schedules yet"
    override val noSchedulesSubtitle = "Create a scheduled recurring transaction with the + button below."
    override val executeNow = "Execute Now"
    override val nextExecutionPrefix = "Next Run:"
    override val newScheduleTitle = "New Scheduled Transaction"
    override val scheduleTitleLabel = "Schedule Title *"
    override val recurrenceFrequencyLabel = "Recurrence Frequency"
    override val createSchedule = "Create Schedule"

    override val preferencesHeader = "REGION, LANGUAGE & CURRENCY"
    override val languageLabel = "App Language"
    override val baseCurrencyLabel = "Base Reporting Currency"
    override val exchangeRatesHeader = "EXCHANGE RATES (1 UNIT = TRY)"
    override val exchangeRatesSubtitle = "Used for multi-currency rollups, net worth, and cross-currency transfers."
    override val editRatesButton = "Edit Rates"
    override val saveRatesButton = "Save Rates"
    override val localLlmSectionHeader = "LOCAL AI (OFFLINE LLM)"
    override val securityHeader = "SECURITY & PRIVACY"
    override val passcodeProtection = "Passcode Protection"
    override val pinActiveDesc = "PIN is active and required upon opening"
    override val pinInactiveDesc = "Protect financial records with a 4-digit PIN"
    override val dataBackupHeader = "DATA & BACKUP"
    override val exportLedgerTitle = "Export Ledger Data"
    override val exportLedgerDesc = "Export to GnuCash XML, QIF, or CSV"
    override val exportButton = "Export"
    override val resetLedgerTitle = "Reset Ledger"
    override val resetLedgerDesc = "Restore default Türkiye multi-currency Chart of Accounts"
    override val resetButton = "Reset"
    override val aboutTitle = "About GnuCash Pocket Plus"
    override val aboutBody = "GnuCash-compatible double-entry accounting ledger with multi-currency support, Turkish & English localization, inline calculator math, and instant 0ms shorthand entry."
    override val copyToClipboard = "Copy to Clipboard"
    override val copiedToast = "copied to clipboard!"
    override val pinPrompt = "Enter your 4-digit PIN to access your ledger"
    override val pinIncorrect = "Incorrect PIN. Try again."
    override val setPinTitle = "Set 4-Digit Passcode"
    override val setPinDesc = "Enter a 4-digit numeric PIN to secure your ledger."
    override val savePin = "Save PIN"
    override val resetConfirmTitle = "Reset Ledger to Default?"
    override val resetConfirmBody = "This will erase all custom transactions and restore the default Türkiye multi-currency Chart of Accounts."
    override val resetToast = "Ledger restored to default Türkiye sample data"

    override val importLedgerTitle = "Import GnuCash File"
    override val importLedgerDesc = "Import .gnucash (GZIP/XML), .xml, .qif, or .csv exported book"
    override val importButton = "Import"
    override val importModeTitle = "Choose Import Mode"
    override val importModeReplace = "Replace Current Ledger (Recommended)"
    override val importModeReplaceDesc = "Clears existing accounts & transactions and loads the imported GnuCash book."
    override val importModeMerge = "Merge Into Current Ledger"
    override val importModeMergeDesc = "Adds imported accounts and transactions alongside your existing ledger."
    override val importingLedger = "Parsing and importing GnuCash file..."
    override val importSuccessTitle = "Import Completed"
    override val importFailedTitle = "Import Failed"
    override val hfModelsButton = "Hugging Face Models (TR)"
    override val hfCatalogTitle = "Hugging Face Local LLM Downloads"
    override val hfCatalogSubtitle = "Curated LiteRT-LM (.litertlm) & MediaPipe (.task) on-device LLMs ranked for Turkish & English double-entry JSON accuracy. Runs 100% offline once downloaded."
    override val hfDirectDownload = "Download In-App"
    override val hfOpenBrowser = "Open on Hugging Face"
    override val hfTokenLabel = "HF Access Token (Optional · Gated Gemma only)"
    override val hfTokenHint = "hf_... (Leave blank for open Qwen models)"
    override val hfLicenseHint = "Gated model: Accept license on Hugging Face first, or download in browser and import from storage."
    override val hfTurkishQuality = "Turkish"
    override val hfMinRamSuffix = "GB+ RAM"
    override val hfCancelDownload = "Cancel Download"
    override val hfTokenSavedBadge = "API Key Saved ✓"
    override val hfTokenSaveButton = "Save"
    override val hfTokenClearButton = "Clear"
    override val hfTokenInfoBanner = "Your Hugging Face Read API Key (hf_...) is stored only on this device and unlocks direct downloads for gated (Gemma) or private models."
    override val hfCustomUrlToggle = "Direct Download Any URL + API Key"
    override val hfCustomUrlLabel = "Hugging Face Model URL or org/repo/file"
    override val hfCustomUrlPlaceholder = "https://huggingface.co/.../resolve/main/model.litertlm"
    override val hfCustomUrlDownloadButton = "Direct Download from URL"

    override val debugLogSectionHeader = "DIAGNOSTICS & DEBUG LOG"
    override val debugLogTitle = "Diagnostic Debug Log"
    override val debugLogDesc = "Captures device specs, local AI engine status, model file header, and import/download errors so you can copy and share for troubleshooting."
    override val debugLogCopyButton = "Copy Log"
    override val debugLogViewButton = "View"
    override val debugLogClearButton = "Clear"
    override val debugLogCopiedToast = "Debug log copied to clipboard!"
    override val debugLogClearedToast = "Debug log cleared"
    override val debugLogEventsSuffix = "events"

    override val importPhaseReading = "Reading and decompressing file..."
    override val importPhaseParsing = "Parsing accounts & transactions..."
    override val importPhaseSaving = "Writing to local database..."
    override val exportPhaseLoading = "Loading ledger records..."
    override val exportPhaseWriting = "Streaming records to file..."
    override val exportPhaseFinalizing = "Compressing and finalizing file..."
    override val exportSaveToFileButton = "Save to File"
    override val exportSuccessTitle = "Export Completed"
    override val exportFailedTitle = "Export Failed"
    override val exportPreviewTruncatedNote = "Preview is capped at 16 KB for instant display. Tap 'Save to File' for the full backup."
    override val durationLabel = "Duration"
    override val fileSizeLabel = "File Size"

    override val periodLast3Months = "3M"
    override val periodLast6Months = "6M"
    override val periodLast12Months = "1Y"
    override val periodCustom = "Custom Range"
    override val customRangeDialogTitle = "Custom Date Range"
    override val customRangeStartPlaceholder = "Start"
    override val customRangeEndPlaceholder = "End"
    override val customRangeApplyButton = "Apply"
    override val customRangeEditHint = "Edit"
    override val daysSuffix = "days"
    override val presetLast7Days = "Last 7 Days"
    override val presetLast14Days = "Last 14 Days"
    override val presetLast30Days = "Last 30 Days"
    override val presetLastYear = "Last Year"
    override val reportTabOverview = "Overview"
    override val reportTabCategories = "Categories"
    override val reportTabAccounts = "Accounts"
    override val reportTabCurrencies = "Currencies"
    override val savingsRateLabel = "Savings Rate"
    override val dailyAvgSpendLabel = "Daily Avg"
    override val txnCountLabel = "Txns"
    override val netWorthTrendTitle = "NET WORTH & BALANCE EVOLUTION"
    override val assetsLineLabel = "Assets"
    override val liabilitiesLineLabel = "Liabilities"
    override val netWorthLineLabel = "Net Worth"
    override val netTrendLabel = "Net Flow"
    override val touchChartHint = "Tap or drag across the chart to inspect exact dates"
    override val categoryModeExpenses = "Expenses"
    override val categoryModeIncome = "Income"
    override val topTransactionsHeader = "TOP TRANSACTIONS"
    override val openRegisterButton = "Open Register"
    override val accountInspectorTitle = "ACCOUNT BALANCE EVOLUTION"
    override val selectAccountPrompt = "Account to Inspect"
    override val periodStartLabel = "Start"
    override val periodEndLabel = "End"
    override val periodChangeLabel = "Change"
    override val inflowLabel = "Inflow (+)"
    override val outflowLabel = "Outflow (-)"
    override val minMaxLabel = "Min / Max"
    override val topAccountMoversHeader = "ACCOUNT MOVERS IN PERIOD"
    override val currencyAllocationTitle = "MULTI-CURRENCY WEALTH ALLOCATION"
    override val debtToAssetRatioLabel = "Debt-to-Asset Ratio"
    override val noDataInPeriod = "No data recorded for this period"
    override val noAccountActivityInPeriod = "No activity for this account in this period"

    override val titleAiDiagnostics = "Parser & Syntax"
    override val aiDiagnosticsNavTitle = "Smart Parser, Syntax & Diagnostics"
    override val aiDiagnosticsNavDesc = "TR/EN shorthand syntax, auto-record, learned memory & debug log"
    override val hybridBrainHeader = "SMART BILINGUAL PARSER (0ms · TR/EN)"
    override val fastBrainBadge = "0ms TR/EN Engine"
    override val learnedMemoryBadgePrefix = "Learned:"
    override val giantWakePolicyTitle = "Shorthand Syntax"
    override val giantWakeManualLabel = "Flow Arrows (-> / <-)"
    override val giantWakeManualDesc = "cash -> groceries 85$ · bank -> travel>flights 420 eur"
    override val giantWakeAutoLabel = "Source & Target Tags (@ / #)"
    override val giantWakeAutoDesc = "@cash 40 groceries + 15 coffee, @card 80 fuel"
    override val giantWakeRulesTitle = "How It Works"
    override val giantWakeRulesBody = "Zero RAM, zero latency. Parses both everyday Turkish/English speech and concise shorthand (->, @, #, +, >, //) directly against your Chart of Accounts, including deep nested folders, multi-item lists, and split payments."
    override val autoRecordTitle = "Auto-Record High Confidence (≥ 90%)"
    override val autoRecordDesc = "Records single clear matches (≥ 90% confidence) directly to your ledger with 1-tap Undo."
    override val autoRecordedBannerPrefix = "Recorded instantly"
    override val undoButton = "Undo"
    override val learnedMemoryTitle = "Learned Merchant Memory"
    override val learnedMemoryDesc = "Every transaction you approve teaches local memory so repeat payees or items match instantly."
    override val clearMemoryButton = "Clear Memory"
    override val memoryClearedToast = "Learned merchant memory cleared"
    override val waitingForGiantBadge = "Pending"

    override val updateLiveRatesButton = "Fetch Live Rates (TCMB)"
    override val updatingLiveRatesLabel = "Fetching live rates..."
    override val historicalFxActiveBadge = "Historical FX Indexed"

    override val exportScopeFull = "Full Book"
    override val exportScopeIncremental = "New Only (Sync)"
    override val exportNoNewTxnsHint = "No new transactions added since your last export."

    override val loadMoreTransactions = "Load More"
    override val showingRecordsFormat = "Showing %d of %d records"
    override val fastBrainToggleTitle = "Fast Brain (Rule Engine)"
    override val fastBrainToggleDesc = "When enabled, handles simple notes instantly without waking the LLM. Turn off to route every note directly to your Local LLM."
    override val fastBrainDisabledBadge = "Local LLM Only"
    override val filterAllTypes = "All"
    override val filterByAccountButton = "Filter Account"
    override val noMatchingAccounts = "No matching accounts"
    override val clearFiltersButton = "Clear Filter"
    override val filterCategoriesPlaceholder = "Search categories or accounts..."
    override val flowOutShort = "From"
    override val flowInShort = "To"
}

fun stringsFor(language: AppLanguage): AppStrings = when (language) {
    AppLanguage.TURKISH -> TurkishStrings
    AppLanguage.ENGLISH -> EnglishStrings
}

val LocalAppStrings = staticCompositionLocalOf<AppStrings> { TurkishStrings }
