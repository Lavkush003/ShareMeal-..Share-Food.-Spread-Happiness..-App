package com.sharemeal.app.feature.verification

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sharemeal.app.R
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.core.media.ImageRepository
import com.sharemeal.app.core.media.ImageReference
import com.sharemeal.app.domain.model.NgoVerificationStatus
import com.sharemeal.app.domain.model.User
import com.sharemeal.app.domain.repository.UserRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NgoVerificationUiState(
    val isLoading: Boolean = true,
    val isSubmitting: Boolean = false,
    val user: User? = null,
    val documentInfo: String = "",
    val documents: List<ImageReference> = emptyList(),
    @StringRes val messageRes: Int? = null,
    val isError: Boolean = false
) {
    val status: NgoVerificationStatus?
        get() = user?.ngoProfile?.verificationStatus

    val canResubmit: Boolean
        get() = status != NgoVerificationStatus.PENDING &&
            status != NgoVerificationStatus.UNDER_REVIEW &&
            status != NgoVerificationStatus.VERIFIED
}

@HiltViewModel
class NgoVerificationViewModel @Inject constructor(
    private val userRepository: UserRepository,
    private val imageRepository: ImageRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(NgoVerificationUiState())
    val uiState: StateFlow<NgoVerificationUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, messageRes = null) }
            when (val result = userRepository.getCurrentUser()) {
                is AppResult.Success -> {
                    val profile = result.data.ngoProfile
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            user = result.data,
                            documentInfo = profile?.verificationDocumentInfo.orEmpty(),
                            documents = profile?.verificationDocuments.orEmpty()
                        )
                    }
                }

                is AppResult.Failure -> {
                    _uiState.update {
                        it.copy(isLoading = false, messageRes = R.string.error_generic, isError = true)
                    }
                }
            }
        }
    }

    fun onDocumentInfoChange(value: String) {
        _uiState.update { it.copy(documentInfo = value, messageRes = null) }
    }

    fun onDocumentsSelected(uris: List<String>) {
        val added = uris.map(imageRepository::createLocalPreview)
        _uiState.update { it.copy(documents = it.documents + added, messageRes = null) }
    }

    fun onDocumentRemoved(document: ImageReference) {
        _uiState.update { it.copy(documents = it.documents - document) }
    }

    fun submit() {
        val state = _uiState.value
        val user = state.user ?: return
        if (state.documentInfo.isBlank()) {
            _uiState.update {
                it.copy(
                    messageRes = R.string.verification_document_info_required,
                    isError = true
                )
            }
            return
        }
        if (state.documents.isEmpty()) {
            _uiState.update {
                it.copy(
                    messageRes = R.string.verification_documents_required,
                    isError = true
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, messageRes = null) }
            val result = userRepository.submitNgoVerification(
                userId = user.id,
                submission = com.sharemeal.app.domain.model.NgoVerificationSubmission(
                    documentInfo = state.documentInfo,
                    documents = state.documents
                )
            )
            _uiState.update {
                when (result) {
                    is AppResult.Success -> it.copy(
                        isSubmitting = false,
                        user = result.data,
                        messageRes = R.string.verification_submit_success,
                        isError = false
                    )

                    is AppResult.Failure -> it.copy(
                        isSubmitting = false,
                        messageRes = R.string.error_generic,
                        isError = true
                    )
                }
            }
        }
    }
}
