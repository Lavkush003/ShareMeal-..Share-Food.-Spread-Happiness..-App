package com.sharemeal.app.feature.safety

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sharemeal.app.R
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.core.media.ImageRepository
import com.sharemeal.app.core.media.ImageReference
import com.sharemeal.app.domain.model.SafetyReport
import com.sharemeal.app.domain.model.SafetyReportReason
import com.sharemeal.app.domain.repository.SafetyReportRepository
import com.sharemeal.app.domain.repository.UserRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SafetyReportsUiState(
    val isLoading: Boolean = true,
    val isSubmitting: Boolean = false,
    val reports: List<SafetyReport> = emptyList(),
    val reason: SafetyReportReason = SafetyReportReason.UNSAFE_FOOD,
    val description: String = "",
    val evidence: List<ImageReference> = emptyList(),
    @StringRes val messageRes: Int? = null,
    val isError: Boolean = false
)

@HiltViewModel
class SafetyReportsViewModel @Inject constructor(
    private val repository: SafetyReportRepository,
    private val userRepository: UserRepository,
    private val imageRepository: ImageRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SafetyReportsUiState())
    val uiState: StateFlow<SafetyReportsUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            when (val userResult = userRepository.getCurrentUser()) {
                is AppResult.Success -> {
                    when (val reportsResult = repository.getMyReports(userResult.data.id)) {
                        is AppResult.Success -> _uiState.update {
                            it.copy(isLoading = false, reports = reportsResult.data)
                        }

                        is AppResult.Failure -> _uiState.update {
                            it.copy(isLoading = false, messageRes = R.string.error_generic, isError = true)
                        }
                    }
                }

                is AppResult.Failure -> _uiState.update {
                    it.copy(isLoading = false, messageRes = R.string.error_generic, isError = true)
                }
            }
        }
    }

    fun onReasonChange(reason: SafetyReportReason) {
        _uiState.update { it.copy(reason = reason, messageRes = null) }
    }

    fun onDescriptionChange(value: String) {
        _uiState.update { it.copy(description = value, messageRes = null) }
    }

    fun onEvidenceSelected(uris: List<String>) {
        val added = uris.map(imageRepository::createLocalPreview)
        _uiState.update { it.copy(evidence = it.evidence + added) }
    }

    fun onEvidenceRemoved(reference: ImageReference) {
        _uiState.update { it.copy(evidence = it.evidence - reference) }
    }

    fun submit(donationId: String?) {
        val state = _uiState.value
        if (state.description.isBlank()) {
            _uiState.update {
                it.copy(
                    messageRes = R.string.safety_report_description_required,
                    isError = true
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, messageRes = null) }
            when (
                val userResult = userRepository.getCurrentUser()
            ) {
                is AppResult.Success -> {
                    val result = repository.submitReport(
                        reporterId = userResult.data.id,
                        reason = state.reason,
                        description = state.description,
                        donationId = donationId?.takeIf { it.isNotBlank() },
                        evidence = state.evidence
                    )
                    _uiState.update {
                        when (result) {
                            is AppResult.Success -> it.copy(
                                isSubmitting = false,
                                description = "",
                                evidence = emptyList(),
                                messageRes = R.string.safety_report_submit_success,
                                isError = false
                            )

                            is AppResult.Failure -> it.copy(
                                isSubmitting = false,
                                messageRes = R.string.error_generic,
                                isError = true
                            )
                        }
                    }
                    load()
                }

                is AppResult.Failure -> _uiState.update {
                    it.copy(isSubmitting = false, messageRes = R.string.error_generic, isError = true)
                }
            }
        }
    }
}
