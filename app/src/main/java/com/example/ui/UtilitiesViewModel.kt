package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BandwidthUnit
import com.example.data.BaseAndUnitConverterEngine
import com.example.data.BaseConversionResult
import com.example.data.BuiltInReferenceCatalog
import com.example.data.CalculatorEngine
import com.example.data.CalculatorHistoryItem
import com.example.data.DataSizeUnit
import com.example.data.LineDiffResult
import com.example.data.NumberBase
import com.example.data.PasswordGeneratorEngine
import com.example.data.PasswordGeneratorOptions
import com.example.data.PasswordStrengthLevel
import com.example.data.ReferenceFilter
import com.example.data.ReferenceItemUi
import com.example.data.TextDiffEngine
import com.example.data.UtilitiesRepository
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.CustomReferenceEntryEntity
import com.example.data.local.CustomReferenceKind
import com.example.data.local.JalaliDate
import com.example.data.local.PersianCalendarUtils
import com.example.data.toUi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

enum class UtilityTab(val labelFa: String) {
    CALCULATOR("ماشین‌حساب"),
    PASSWORD("تولید رمز"),
    CONVERTER("مبدل مبنا و واحد"),
    DATE_CONVERTER("تبدیل تاریخ"),
    TEXT_DIFF("مقایسه‌گر متن"),
    REFERENCE("پورت و کد خطا")
}

data class CalculatorUiState(
    val expression: String = "",
    val livePreview: String? = null,
    val lastResult: String = "0",
    val errorFa: String? = null,
    val history: List<CalculatorHistoryItem> = emptyList()
)

data class PasswordGeneratorUiState(
    val options: PasswordGeneratorOptions = PasswordGeneratorOptions(),
    val generatedPassword: String = "",
    val strength: PasswordStrengthLevel = PasswordStrengthLevel.STRONG,
    val entropyBits: Int = 0,
    val errorFa: String? = null
)

data class ConverterUiState(
    val baseInput: String = "255",
    val activeBase: NumberBase = NumberBase.DECIMAL,
    val baseResult: BaseConversionResult = BaseAndUnitConverterEngine.convertBase("255", NumberBase.DECIMAL),
    val storageInput: String = "4",
    val storageUnit: DataSizeUnit = DataSizeUnit.GB,
    val useBinary1024: Boolean = true,
    val storageResults: Map<DataSizeUnit, String> = BaseAndUnitConverterEngine.convertStorageSizes("4", DataSizeUnit.GB, true).getOrDefault(emptyMap()),
    val storageErrorFa: String? = null,
    val bandwidthInput: String = "100",
    val bandwidthUnit: BandwidthUnit = BandwidthUnit.MBPS,
    val bandwidthResults: Map<BandwidthUnit, String> = BaseAndUnitConverterEngine.convertBandwidth("100", BandwidthUnit.MBPS).getOrDefault(emptyMap()),
    val bandwidthErrorFa: String? = null
)

data class DateConverterUiState(
    val jYearInput: String = "",
    val jMonthInput: String = "",
    val jDayInput: String = "",
    val jalaliToGregorianIso: String = "",
    val jalaliToGregorianWeekdayFa: String = "",
    val jalaliToReadableFa: String = "",
    val jalaliErrorFa: String? = null,
    val gYearInput: String = "",
    val gMonthInput: String = "",
    val gDayInput: String = "",
    val gregorianToJalaliFa: String = "",
    val gregorianToJalaliReadableFa: String = "",
    val gregorianWeekdayFa: String = "",
    val gregorianErrorFa: String? = null,
    val diffStartDate: JalaliDate = PersianCalendarUtils.epochMillisToJalali(System.currentTimeMillis()),
    val diffEndDate: JalaliDate = PersianCalendarUtils.addDaysToMillis(System.currentTimeMillis(), 30)
        .let { PersianCalendarUtils.epochMillisToJalali(it) },
    val daysDifference: Long = 30L
) {
    companion object {
        fun initialNow(nowMillis: Long = System.currentTimeMillis()): DateConverterUiState {
            val todayJ = PersianCalendarUtils.epochMillisToJalali(nowMillis)
            val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
            val gy = cal.get(Calendar.YEAR)
            val gm = cal.get(Calendar.MONTH) + 1
            val gd = cal.get(Calendar.DAY_OF_MONTH)
            val plus30J = PersianCalendarUtils.epochMillisToJalali(
                PersianCalendarUtils.addDaysToMillis(nowMillis, 30)
            )
            return computeAll(
                DateConverterUiState(
                    jYearInput = todayJ.year.toString(),
                    jMonthInput = todayJ.month.toString(),
                    jDayInput = todayJ.day.toString(),
                    gYearInput = gy.toString(),
                    gMonthInput = gm.toString(),
                    gDayInput = gd.toString(),
                    diffStartDate = todayJ,
                    diffEndDate = plus30J
                )
            )
        }

        fun computeAll(state: DateConverterUiState): DateConverterUiState {
            val jy = PersianCalendarUtils.toAsciiDigits(state.jYearInput).trim().toIntOrNull()
            val jm = PersianCalendarUtils.toAsciiDigits(state.jMonthInput).trim().toIntOrNull()
            val jd = PersianCalendarUtils.toAsciiDigits(state.jDayInput).trim().toIntOrNull()

            var jIso = ""
            var jWeekday = ""
            var jReadable = ""
            var jErr: String? = null
            if (jy == null || jm == null || jd == null || jy !in 1300..1599 || jm !in 1..12) {
                jErr = "سال (۱۳۰۰ تا ۱۵۹۹) و ماه (۱ تا ۱۲) را معتبر وارد کنید."
            } else {
                val maxDay = PersianCalendarUtils.daysInJalaliMonth(jy, jm)
                if (jd !in 1..maxDay) {
                    jErr = "روز این ماه باید بین ۱ تا $maxDay باشد."
                } else {
                    val date = JalaliDate(jy, jm, jd)
                    val (gy, gm, gd) = PersianCalendarUtils.jalaliToGregorian(jy, jm, jd)
                    jIso = String.format(Locale.US, "%04d-%02d-%02d", gy, gm, gd)
                    jWeekday = PersianCalendarUtils.weekdayNameFaForGregorian(gy, gm, gd)
                    jReadable = PersianCalendarUtils.toPersianDigits(PersianCalendarUtils.formatJalaliReadable(date))
                }
            }

            val gy = PersianCalendarUtils.toAsciiDigits(state.gYearInput).trim().toIntOrNull()
            val gm = PersianCalendarUtils.toAsciiDigits(state.gMonthInput).trim().toIntOrNull()
            val gd = PersianCalendarUtils.toAsciiDigits(state.gDayInput).trim().toIntOrNull()

            var gToJ = ""
            var gToJReadable = ""
            var gWeekday = ""
            var gErr: String? = null
            if (gy == null || gm == null || gd == null || !PersianCalendarUtils.isValidGregorianDate(gy, gm, gd)) {
                gErr = "تاریخ میلادی معتبر (سال ۱۹۰۰ تا ۲۲۰۰) وارد کنید."
            } else {
                val jalali = PersianCalendarUtils.gregorianToJalali(gy, gm, gd)
                gToJ = PersianCalendarUtils.toPersianDigits(PersianCalendarUtils.formatJalaliNumeric(jalali))
                gToJReadable = PersianCalendarUtils.toPersianDigits(PersianCalendarUtils.formatJalaliReadable(jalali))
                gWeekday = PersianCalendarUtils.weekdayNameFaForGregorian(gy, gm, gd)
            }

            val diff = PersianCalendarUtils.daysBetweenJalali(state.diffStartDate, state.diffEndDate)

            return state.copy(
                jalaliToGregorianIso = jIso,
                jalaliToGregorianWeekdayFa = jWeekday,
                jalaliToReadableFa = jReadable,
                jalaliErrorFa = jErr,
                gregorianToJalaliFa = gToJ,
                gregorianToJalaliReadableFa = gToJReadable,
                gregorianWeekdayFa = gWeekday,
                gregorianErrorFa = gErr,
                daysDifference = diff
            )
        }
    }
}

data class TextDiffUiState(
    val beforeText: String = "",
    val afterText: String = "",
    val diffResult: LineDiffResult = LineDiffResult()
)

data class ReferenceEntryEditorState(
    val editingId: String? = null,
    val kind: String = CustomReferenceKind.PORT,
    val codeOrPort: String = "",
    val protocolOrSource: String = "",
    val titleFa: String = "",
    val descriptionFa: String = "",
    val noteFa: String = "",
    val validationErrorFa: String? = null
) {
    val isEditing: Boolean get() = editingId != null

    companion object {
        fun createNew(defaultKind: String = CustomReferenceKind.PORT) = ReferenceEntryEditorState(
            kind = CustomReferenceKind.normalize(defaultKind),
            protocolOrSource = if (defaultKind == CustomReferenceKind.PORT) "TCP" else ""
        )

        fun fromItem(item: ReferenceItemUi) = ReferenceEntryEditorState(
            editingId = item.id,
            kind = item.kind,
            codeOrPort = item.codeOrPort,
            protocolOrSource = item.protocolOrSource,
            titleFa = item.titleFa,
            descriptionFa = item.descriptionFa,
            noteFa = item.noteFa
        )
    }
}

data class ReferenceSectionUiState(
    val searchQuery: String = "",
    val selectedFilter: ReferenceFilter = ReferenceFilter.ALL,
    val allItems: List<ReferenceItemUi> = BuiltInReferenceCatalog.builtInItems,
    val editorForm: ReferenceEntryEditorState? = null,
    val deleteConfirmTarget: ReferenceItemUi? = null,
    val isSaving: Boolean = false
) {
    val customCount: Int get() = allItems.count { it.isCustom }

    val filteredItems: List<ReferenceItemUi>
        get() {
            val tokens = searchQuery.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return allItems.filter { item ->
                val matchesFilter = when (selectedFilter) {
                    ReferenceFilter.ALL -> true
                    ReferenceFilter.PORTS -> item.kind == CustomReferenceKind.PORT
                    ReferenceFilter.HTTP -> item.kind == CustomReferenceKind.HTTP
                    ReferenceFilter.ERRORS -> item.kind == CustomReferenceKind.ERROR
                    ReferenceFilter.CUSTOM -> item.isCustom
                }
                val matchesSearch = if (tokens.isEmpty()) {
                    true
                } else {
                    val searchable = buildString {
                        append(item.codeOrPort).append(' ')
                        append(item.protocolOrSource).append(' ')
                        append(item.titleFa).append(' ')
                        append(item.descriptionFa).append(' ')
                        append(item.noteFa).append(' ')
                        append(item.kind)
                    }
                    tokens.all { token -> searchable.contains(token, ignoreCase = true) }
                }
                matchesFilter && matchesSearch
            }
        }
}

data class UtilitiesUiState(
    val selectedTab: UtilityTab = UtilityTab.CALCULATOR,
    val calculator: CalculatorUiState = CalculatorUiState(),
    val password: PasswordGeneratorUiState = PasswordGeneratorUiState(),
    val converter: ConverterUiState = ConverterUiState(),
    val dateConverter: DateConverterUiState = DateConverterUiState.initialNow(),
    val textDiff: TextDiffUiState = TextDiffUiState(),
    val reference: ReferenceSectionUiState = ReferenceSectionUiState()
)

class UtilitiesViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getInstance(application).commandDao()
    private val repository = UtilitiesRepository(dao, AppPreferences(application))

    private val _selectedTab = MutableStateFlow(UtilityTab.CALCULATOR)
    private val _calculator = MutableStateFlow(CalculatorUiState())
    private val _password = MutableStateFlow(buildInitialPasswordState())
    private val _converter = MutableStateFlow(ConverterUiState())
    private val _dateConverter = MutableStateFlow(DateConverterUiState.initialNow())
    private val _textDiff = MutableStateFlow(TextDiffUiState())

    private val _refSearchQuery = MutableStateFlow("")
    private val _refFilter = MutableStateFlow(ReferenceFilter.ALL)
    private val _refEditor = MutableStateFlow<ReferenceEntryEditorState?>(null)
    private val _refDeleteConfirm = MutableStateFlow<ReferenceItemUi?>(null)
    private val _refIsSaving = MutableStateFlow(false)

    private val referenceStateFlow = combine(
        repository.customReferenceEntriesFlow,
        _refSearchQuery,
        _refFilter,
        _refEditor,
        _refDeleteConfirm,
        _refIsSaving
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val customEntities = values[0] as List<CustomReferenceEntryEntity>
        val query = values[1] as String
        val filter = values[2] as ReferenceFilter
        val editor = values[3] as ReferenceEntryEditorState?
        val deleteTarget = values[4] as ReferenceItemUi?
        val saving = values[5] as Boolean

        val merged = customEntities.map { it.toUi() } + BuiltInReferenceCatalog.builtInItems
        ReferenceSectionUiState(
            searchQuery = query,
            selectedFilter = filter,
            allItems = merged,
            editorForm = editor,
            deleteConfirmTarget = deleteTarget,
            isSaving = saving
        )
    }

    val uiState: StateFlow<UtilitiesUiState> = combine(
        _selectedTab,
        _calculator,
        _password,
        _converter,
        _dateConverter,
        _textDiff,
        referenceStateFlow
    ) { values ->
        UtilitiesUiState(
            selectedTab = values[0] as UtilityTab,
            calculator = values[1] as CalculatorUiState,
            password = values[2] as PasswordGeneratorUiState,
            converter = values[3] as ConverterUiState,
            dateConverter = values[4] as DateConverterUiState,
            textDiff = values[5] as TextDiffUiState,
            reference = values[6] as ReferenceSectionUiState
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UtilitiesUiState(password = _password.value)
    )

    fun selectTab(tab: UtilityTab) {
        _selectedTab.value = tab
    }

    // -----------------------------------------------------------------------
    // 1. Calculator Actions
    // -----------------------------------------------------------------------

    fun appendCalcToken(token: String) {
        _calculator.update { cur ->
            val updatedExpr = cur.expression + token
            cur.copy(
                expression = updatedExpr,
                livePreview = CalculatorEngine.tryEvaluatePreview(updatedExpr),
                errorFa = null
            )
        }
    }

    fun updateCalcExpression(expr: String) {
        _calculator.update { cur ->
            cur.copy(
                expression = expr,
                livePreview = CalculatorEngine.tryEvaluatePreview(expr),
                errorFa = null
            )
        }
    }

    fun backspaceCalc() {
        _calculator.update { cur ->
            if (cur.expression.isEmpty()) {
                cur.copy(errorFa = null)
            } else {
                val updated = cur.expression.dropLast(1)
                cur.copy(
                    expression = updated,
                    livePreview = CalculatorEngine.tryEvaluatePreview(updated),
                    errorFa = null
                )
            }
        }
    }

    fun clearCalc() {
        _calculator.update { cur ->
            cur.copy(
                expression = "",
                livePreview = null,
                lastResult = "0",
                errorFa = null
            )
        }
    }

    fun evaluateCalc() {
        val currentExpr = _calculator.value.expression
        if (currentExpr.isBlank()) return
        val res = CalculatorEngine.evaluate(currentExpr)
        res.onSuccess { answer ->
            _calculator.update { cur ->
                val item = CalculatorHistoryItem(expression = currentExpr, result = answer)
                val nextHistory = (listOf(item) + cur.history.filterNot {
                    it.expression == item.expression && it.result == item.result
                }).take(10)
                cur.copy(
                    expression = answer,
                    livePreview = null,
                    lastResult = answer,
                    errorFa = null,
                    history = nextHistory
                )
            }
        }.onFailure { err ->
            _calculator.update { cur ->
                cur.copy(errorFa = err.localizedMessage ?: "عبارت نامعتبر است")
            }
        }
    }

    fun applyCalcHistoryItem(item: CalculatorHistoryItem) {
        _calculator.update { cur ->
            cur.copy(
                expression = item.result,
                livePreview = null,
                lastResult = item.result,
                errorFa = null
            )
        }
    }

    fun clearCalcHistory() {
        _calculator.update { it.copy(history = emptyList()) }
    }

    // -----------------------------------------------------------------------
    // 2. Password Generator Actions
    // -----------------------------------------------------------------------

    private fun buildInitialPasswordState(): PasswordGeneratorUiState {
        val opts = PasswordGeneratorOptions()
        val generated = PasswordGeneratorEngine.generate(opts).getOrNull()
        return PasswordGeneratorUiState(
            options = opts,
            generatedPassword = generated?.password.orEmpty(),
            strength = generated?.strength ?: PasswordStrengthLevel.STRONG,
            entropyBits = generated?.entropyBits ?: 0,
            errorFa = null
        )
    }

    fun updatePasswordOptions(transform: (PasswordGeneratorOptions) -> PasswordGeneratorOptions) {
        val updatedOpts = transform(_password.value.options)
        generatePasswordWithOptions(updatedOpts)
    }

    fun regeneratePassword() {
        generatePasswordWithOptions(_password.value.options)
    }

    private fun generatePasswordWithOptions(options: PasswordGeneratorOptions) {
        val res = PasswordGeneratorEngine.generate(options)
        res.onSuccess { generated ->
            _password.value = PasswordGeneratorUiState(
                options = options,
                generatedPassword = generated.password,
                strength = generated.strength,
                entropyBits = generated.entropyBits,
                errorFa = null
            )
        }.onFailure { err ->
            _password.update { cur ->
                cur.copy(
                    options = options,
                    errorFa = err.localizedMessage ?: "حداقل یک مجموعه کاراکتر را انتخاب کنید."
                )
            }
        }
    }

    // -----------------------------------------------------------------------
    // 3. Base & Unit Converter Actions
    // -----------------------------------------------------------------------

    fun updateBaseInput(input: String, sourceBase: NumberBase) {
        val converted = BaseAndUnitConverterEngine.convertBase(input, sourceBase)
        _converter.update { cur ->
            cur.copy(
                baseInput = input,
                activeBase = sourceBase,
                baseResult = converted
            )
        }
    }

    fun updateStorageConversion(
        rawValue: String = _converter.value.storageInput,
        unit: DataSizeUnit = _converter.value.storageUnit,
        useBinary1024: Boolean = _converter.value.useBinary1024
    ) {
        val res = BaseAndUnitConverterEngine.convertStorageSizes(rawValue, unit, useBinary1024)
        _converter.update { cur ->
            cur.copy(
                storageInput = rawValue,
                storageUnit = unit,
                useBinary1024 = useBinary1024,
                storageResults = res.getOrDefault(cur.storageResults),
                storageErrorFa = res.exceptionOrNull()?.localizedMessage
            )
        }
    }

    fun updateBandwidthConversion(
        rawValue: String = _converter.value.bandwidthInput,
        unit: BandwidthUnit = _converter.value.bandwidthUnit
    ) {
        val res = BaseAndUnitConverterEngine.convertBandwidth(rawValue, unit)
        _converter.update { cur ->
            cur.copy(
                bandwidthInput = rawValue,
                bandwidthUnit = unit,
                bandwidthResults = res.getOrDefault(cur.bandwidthResults),
                bandwidthErrorFa = res.exceptionOrNull()?.localizedMessage
            )
        }
    }

    // -----------------------------------------------------------------------
    // 4. Date Converter Actions
    // -----------------------------------------------------------------------

    fun updateJalaliInput(year: String? = null, month: String? = null, day: String? = null) {
        _dateConverter.update { cur ->
            DateConverterUiState.computeAll(
                cur.copy(
                    jYearInput = year ?: cur.jYearInput,
                    jMonthInput = month ?: cur.jMonthInput,
                    jDayInput = day ?: cur.jDayInput
                )
            )
        }
    }

    fun updateGregorianInput(year: String? = null, month: String? = null, day: String? = null) {
        _dateConverter.update { cur ->
            DateConverterUiState.computeAll(
                cur.copy(
                    gYearInput = year ?: cur.gYearInput,
                    gMonthInput = month ?: cur.gMonthInput,
                    gDayInput = day ?: cur.gDayInput
                )
            )
        }
    }

    fun setConverterToToday() {
        _dateConverter.value = DateConverterUiState.initialNow()
    }

    fun updateDiffDates(start: JalaliDate? = null, end: JalaliDate? = null) {
        _dateConverter.update { cur ->
            DateConverterUiState.computeAll(
                cur.copy(
                    diffStartDate = start ?: cur.diffStartDate,
                    diffEndDate = end ?: cur.diffEndDate
                )
            )
        }
    }

    // -----------------------------------------------------------------------
    // 5. Text Diff & Cleaner Actions
    // -----------------------------------------------------------------------

    fun updateBeforeText(text: String) {
        _textDiff.update { cur ->
            cur.copy(
                beforeText = text,
                diffResult = TextDiffEngine.computeLineDiff(text, cur.afterText)
            )
        }
    }

    fun updateAfterText(text: String) {
        _textDiff.update { cur ->
            cur.copy(
                afterText = text,
                diffResult = TextDiffEngine.computeLineDiff(cur.beforeText, text)
            )
        }
    }

    fun removeDuplicateLinesInAfterText() {
        val cleaned = TextDiffEngine.removeDuplicateLines(_textDiff.value.afterText)
        updateAfterText(cleaned)
    }

    fun removeExtraBlankLinesInAfterText() {
        val cleaned = TextDiffEngine.removeExtraBlankLines(_textDiff.value.afterText)
        updateAfterText(cleaned)
    }

    fun removeDuplicateLinesInBeforeText() {
        val cleaned = TextDiffEngine.removeDuplicateLines(_textDiff.value.beforeText)
        updateBeforeText(cleaned)
    }

    fun removeExtraBlankLinesInBeforeText() {
        val cleaned = TextDiffEngine.removeExtraBlankLines(_textDiff.value.beforeText)
        updateBeforeText(cleaned)
    }

    fun swapDiffTexts() {
        _textDiff.update { cur ->
            cur.copy(
                beforeText = cur.afterText,
                afterText = cur.beforeText,
                diffResult = TextDiffEngine.computeLineDiff(cur.afterText, cur.beforeText)
            )
        }
    }

    fun clearDiffTexts() {
        _textDiff.value = TextDiffUiState()
    }

    // -----------------------------------------------------------------------
    // 6. Port & Error Reference Actions
    // -----------------------------------------------------------------------

    fun updateReferenceSearch(query: String) {
        _refSearchQuery.value = query
    }

    fun selectReferenceFilter(filter: ReferenceFilter) {
        _refFilter.value = filter
    }

    fun openNewCustomReference(defaultKind: String = CustomReferenceKind.PORT) {
        _refEditor.value = ReferenceEntryEditorState.createNew(defaultKind)
    }

    fun openEditCustomReference(item: ReferenceItemUi) {
        if (!item.isCustom) return
        _refEditor.value = ReferenceEntryEditorState.fromItem(item)
    }

    fun updateReferenceEditorForm(transform: (ReferenceEntryEditorState) -> ReferenceEntryEditorState) {
        val current = _refEditor.value ?: return
        _refEditor.value = transform(current).copy(validationErrorFa = null)
    }

    fun closeReferenceEditor() {
        _refEditor.value = null
        _refIsSaving.value = false
    }

    fun saveReferenceEntry(onResult: (Result<Boolean>) -> Unit) {
        val form = _refEditor.value ?: return
        val cleanCode = form.codeOrPort.trim()
        val cleanTitle = form.titleFa.trim()
        if (cleanCode.isEmpty()) {
            _refEditor.value = form.copy(validationErrorFa = "کد یا شماره پورت نمی‌تواند خالی باشد.")
            return
        }
        if (cleanTitle.isEmpty()) {
            _refEditor.value = form.copy(validationErrorFa = "عنوان فارسی مورد نمی‌تواند خالی باشد.")
            return
        }

        val isNew = !form.isEditing
        _refIsSaving.value = true
        viewModelScope.launch {
            val res = runCatching {
                repository.saveCustomEntry(
                    existingId = form.editingId,
                    kind = form.kind,
                    codeOrPort = cleanCode,
                    protocolOrSource = form.protocolOrSource,
                    titleFa = cleanTitle,
                    descriptionFa = form.descriptionFa,
                    noteFa = form.noteFa
                )
            }
            _refIsSaving.value = false
            res.onSuccess {
                _refEditor.value = null
                onResult(Result.success(isNew))
            }.onFailure { err ->
                _refEditor.value = form.copy(
                    validationErrorFa = err.localizedMessage ?: "خطا در ذخیره مورد سفارشی."
                )
                onResult(Result.failure(err))
            }
        }
    }

    fun requestDeleteCustomReference(item: ReferenceItemUi) {
        if (!item.isCustom) return
        _refDeleteConfirm.value = item
    }

    fun dismissDeleteCustomReference() {
        _refDeleteConfirm.value = null
    }

    fun confirmDeleteCustomReference(onDone: (ReferenceItemUi) -> Unit = {}) {
        val target = _refDeleteConfirm.value ?: return
        if (!target.isCustom) {
            _refDeleteConfirm.value = null
            return
        }
        viewModelScope.launch {
            repository.deleteCustomEntry(target.id)
            _refDeleteConfirm.value = null
            onDone(target)
        }
    }

    fun formatDaysDifferenceFa(diff: Long): String {
        val absDays = abs(diff)
        val weeks = absDays / 7
        val remDays = absDays % 7
        val weeksSuffix = if (weeks > 0) {
            " ($weeks هفته" + (if (remDays > 0) " و $remDays روز" else "") + ")"
        } else {
            ""
        }
        return when {
            diff == 0L -> "۰ روز (دو تاریخ یکسان هستند)"
            diff > 0L -> "$absDays روز فاصله$weeksSuffix"
            else -> "$absDays روز اختلاف (تاریخ پایان قبل از شروع است)$weeksSuffix"
        }
    }
}
