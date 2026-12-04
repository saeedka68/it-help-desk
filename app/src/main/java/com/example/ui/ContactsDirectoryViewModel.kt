package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ContactsDirectoryRepository
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.DirectoryContactEntity
import com.example.widget.ITToolkitWidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ContactEditorFormState(
    val editingId: String? = null,
    val name: String = "",
    val roleOrCompany: String = "",
    val phone: String = "",
    val extensionOrEmail: String = "",
    val notes: String = "",
    val tag: String = "ISP / دیتاسنتر",
    val isPinned: Boolean = false,
    val initialName: String = "",
    val initialRoleOrCompany: String = "",
    val initialPhone: String = "",
    val initialExtensionOrEmail: String = "",
    val initialNotes: String = "",
    val initialTag: String = "ISP / دیتاسنتر",
    val initialPinned: Boolean = false,
    val validationError: String? = null
) {
    val isEditing: Boolean get() = editingId != null

    val hasUnsavedChanges: Boolean
        get() = name != initialName ||
            roleOrCompany != initialRoleOrCompany ||
            phone != initialPhone ||
            extensionOrEmail != initialExtensionOrEmail ||
            notes != initialNotes ||
            tag != initialTag ||
            isPinned != initialPinned

    companion object {
        val DEFAULT_TAGS = listOf(
            "ISP / دیتاسنتر",
            "تیم داخلی",
            "پیمانکار / فروشنده",
            "اضطراری / Escalation",
            "امنیت و زیرساخت",
            "سایر"
        )

        fun createNew() = ContactEditorFormState()

        fun fromEntity(contact: DirectoryContactEntity) = ContactEditorFormState(
            editingId = contact.id,
            name = contact.name,
            roleOrCompany = contact.roleOrCompany,
            phone = contact.phone,
            extensionOrEmail = contact.extensionOrEmail,
            notes = contact.notes,
            tag = contact.tag.ifBlank { "ISP / دیتاسنتر" },
            isPinned = contact.isPinned,
            initialName = contact.name,
            initialRoleOrCompany = contact.roleOrCompany,
            initialPhone = contact.phone,
            initialExtensionOrEmail = contact.extensionOrEmail,
            initialNotes = contact.notes,
            initialTag = contact.tag.ifBlank { "ISP / دیتاسنتر" },
            initialPinned = contact.isPinned
        )
    }
}

data class ContactsDirectoryUiState(
    val allContacts: List<DirectoryContactEntity> = emptyList(),
    val searchQuery: String = "",
    val selectedTag: String = "همه",
    val editorForm: ContactEditorFormState? = null,
    val isSaving: Boolean = false
) {
    val availableTags: List<String>
        get() = buildList {
            add("همه")
            val fromDb = allContacts.map { it.tag.trim() }.filter { it.isNotEmpty() }
            addAll((ContactEditorFormState.DEFAULT_TAGS + fromDb).distinct())
        }

    val filteredContacts: List<DirectoryContactEntity>
        get() {
            val tokens = searchQuery.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return allContacts.filter { contact ->
                val matchesTag = selectedTag == "همه" ||
                    contact.tag.equals(selectedTag, ignoreCase = true)
                val matchesQuery = if (tokens.isEmpty()) {
                    true
                } else {
                    val searchable = buildString {
                        append(contact.name).append(' ')
                        append(contact.roleOrCompany).append(' ')
                        append(contact.phone).append(' ')
                        append(contact.extensionOrEmail).append(' ')
                        append(contact.notes).append(' ')
                        append(contact.tag)
                    }
                    tokens.all { t -> searchable.contains(t, ignoreCase = true) }
                }
                matchesTag && matchesQuery
            }
        }
}

class ContactsDirectoryViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getInstance(application).commandDao()
    private val repository = ContactsDirectoryRepository(dao, AppPreferences(application))

    private val _searchQuery = MutableStateFlow("")
    private val _selectedTag = MutableStateFlow("همه")
    private val _editorForm = MutableStateFlow<ContactEditorFormState?>(null)
    private val _isSaving = MutableStateFlow(false)

    val uiState: StateFlow<ContactsDirectoryUiState> = combine(
        repository.allContactsFlow,
        _searchQuery,
        _selectedTag,
        _editorForm,
        _isSaving
    ) { contacts, query, tag, editor, saving ->
        ContactsDirectoryUiState(
            allContacts = contacts,
            searchQuery = query,
            selectedTag = tag,
            editorForm = editor,
            isSaving = saving
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ContactsDirectoryUiState()
    )

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectTag(tag: String) {
        _selectedTag.value = tag
    }

    fun openNewContactEditor() {
        _editorForm.value = ContactEditorFormState.createNew()
    }

    fun openEditContactEditor(contact: DirectoryContactEntity) {
        _editorForm.value = ContactEditorFormState.fromEntity(contact)
    }

    fun updateEditorForm(transform: (ContactEditorFormState) -> ContactEditorFormState) {
        val current = _editorForm.value ?: return
        _editorForm.value = transform(current).copy(validationError = null)
    }

    fun closeEditor() {
        _editorForm.value = null
        _isSaving.value = false
    }

    fun saveActiveContact(onResult: (Result<Boolean>) -> Unit) {
        val form = _editorForm.value ?: return
        val cleanName = form.name.trim()
        val cleanPhone = form.phone.trim()
        val cleanExtOrEmail = form.extensionOrEmail.trim()

        when {
            cleanName.isEmpty() -> {
                _editorForm.value = form.copy(validationError = "نام پشتیبان، تیم یا شرکت پشتیبانی نمی‌تواند خالی باشد.")
                return
            }
            cleanPhone.isEmpty() && cleanExtOrEmail.isEmpty() -> {
                _editorForm.value = form.copy(validationError = "حداقل شماره تماس یا داخلی/ایمیل را وارد کنید.")
                return
            }
        }

        val isNew = !form.isEditing
        _isSaving.value = true
        viewModelScope.launch {
            val res = runCatching {
                repository.saveContact(
                    existingId = form.editingId,
                    name = cleanName,
                    roleOrCompany = form.roleOrCompany,
                    phone = cleanPhone,
                    extensionOrEmail = cleanExtOrEmail,
                    notes = form.notes,
                    tag = form.tag.ifBlank { "عمومی" },
                    isPinned = form.isPinned
                )
            }
            _isSaving.value = false
            res.onSuccess {
                _editorForm.value = null
                ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
                onResult(Result.success(isNew))
            }.onFailure { err ->
                _editorForm.value = form.copy(
                    validationError = err.localizedMessage ?: "خطا در ذخیره اطلاعات پشتیبان"
                )
                onResult(Result.failure(err))
            }
        }
    }

    fun togglePin(contact: DirectoryContactEntity) {
        viewModelScope.launch {
            repository.setPinned(contact.id, !contact.isPinned)
            ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
        }
    }

    fun deleteContact(id: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteContact(id)
            ITToolkitWidgetUpdater.requestAsyncUpdate(getApplication())
            onDone()
        }
    }
}
