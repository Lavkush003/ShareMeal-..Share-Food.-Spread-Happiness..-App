package com.sharemeal.app.feature.safety

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sharemeal.app.R
import com.sharemeal.app.core.media.ImageReference
import com.sharemeal.app.core.ui.Spacing
import com.sharemeal.app.core.ui.components.FeedbackBanner
import com.sharemeal.app.core.ui.components.FeedbackType
import com.sharemeal.app.core.ui.components.LoadingState
import com.sharemeal.app.core.ui.components.ShareMealButton
import com.sharemeal.app.core.ui.components.ShareMealOutlinedButton
import com.sharemeal.app.core.ui.components.ShareMealTopAppBar
import com.sharemeal.app.domain.model.SafetyReport
import com.sharemeal.app.domain.model.SafetyReportReason
import com.sharemeal.app.domain.model.SafetyReportStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SafetyReportsScreen(
    onBack: () -> Unit,
    onAddReport: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SafetyReportsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            ShareMealTopAppBar(
                title = stringResource(R.string.safety_reports_title),
                onBack = onBack
            )
        }
    ) { innerPadding ->
        if (state.isLoading) {
            LoadingState(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                message = stringResource(R.string.profile_loading)
            )
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            ShareMealButton(
                text = stringResource(R.string.safety_report_screen_title),
                onClick = onAddReport
            )

            if (state.reports.isEmpty()) {
                Text(
                    text = stringResource(R.string.safety_reports_empty),
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            state.reports.forEach { report -> ReportCard(report = report) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReportSafetyScreen(
    onBack: () -> Unit,
    donationId: String? = null,
    modifier: Modifier = Modifier,
    viewModel: SafetyReportsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val evidencePicker = rememberLauncherForActivityResult(
        contract = PickMultipleVisualMedia(MAX_EVIDENCE)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.onEvidenceSelected(uris.map { it.toString() })
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            ShareMealTopAppBar(
                title = stringResource(R.string.safety_report_screen_title),
                onBack = onBack
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            state.messageRes?.let { messageRes ->
                FeedbackBanner(
                    message = stringResource(messageRes),
                    type = if (state.isError) FeedbackType.ERROR else FeedbackType.SUCCESS
                )
            }

            Text(
                text = stringResource(R.string.safety_report_reason_label),
                style = MaterialTheme.typography.titleMedium
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                SafetyReportReason.entries.forEach { reason ->
                    FilterChip(
                        selected = state.reason == reason,
                        onClick = { viewModel.onReasonChange(reason) },
                        label = { Text(text = reasonLabel(reason)) }
                    )
                }
            }

            OutlinedTextField(
                value = state.description,
                onValueChange = viewModel::onDescriptionChange,
                label = { Text(text = stringResource(R.string.safety_report_description_label)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 4
            )

            Text(
                text = stringResource(R.string.safety_report_evidence_label),
                style = MaterialTheme.typography.titleMedium
            )
            state.evidence.forEach { reference ->
                Text(
                    text = evidenceLabel(reference),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            ShareMealOutlinedButton(
                text = stringResource(R.string.safety_report_add_evidence),
                onClick = {
                    evidencePicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                },
                enabled = state.evidence.size < MAX_EVIDENCE
            )

            ShareMealButton(
                text = stringResource(R.string.safety_report_submit),
                onClick = { viewModel.submit(donationId) },
                isLoading = state.isSubmitting
            )
        }
    }
}

@Composable
private fun ReportCard(report: SafetyReport) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(Spacing.md)) {
            Text(
                text = reasonLabel(report.reason),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(Spacing.xs))
            Text(text = report.description, style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(Spacing.xs))
            Text(
                text = stringResource(statusLabel(report.status)),
                style = MaterialTheme.typography.labelMedium
            )
            Spacer(modifier = Modifier.height(Spacing.sm))
            Text(
                text = stringResource(R.string.safety_report_audit_history),
                style = MaterialTheme.typography.labelMedium
            )
            report.auditHistory.forEach { entry ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "${entry.actorRole}: ${entry.note}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stringResource(statusLabel(entry.status)),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
private fun reasonLabel(reason: SafetyReportReason): String = when (reason) {
    SafetyReportReason.UNSAFE_FOOD -> stringResource(R.string.safety_report_reason_unsafe_food)
    SafetyReportReason.DAMAGED_PACKAGING ->
        stringResource(R.string.safety_report_reason_damaged_packaging)
    SafetyReportReason.FALSE_DONATION ->
        stringResource(R.string.safety_report_reason_false_donation)
    SafetyReportReason.FAKE_NGO_ACCOUNT ->
        stringResource(R.string.safety_report_reason_fake_ngo)
    SafetyReportReason.MISSED_COLLECTION ->
        stringResource(R.string.safety_report_reason_missed_collection)
    SafetyReportReason.INCORRECT_QUANTITY ->
        stringResource(R.string.safety_report_reason_incorrect_quantity)
    SafetyReportReason.INFORMATION_MISUSE ->
        stringResource(R.string.safety_report_reason_information_misuse)
}

private fun statusLabel(status: SafetyReportStatus): Int = when (status) {
    SafetyReportStatus.OPEN -> R.string.safety_report_status_open
    SafetyReportStatus.UNDER_REVIEW -> R.string.safety_report_status_under_review
    SafetyReportStatus.RESOLVED -> R.string.safety_report_status_resolved
    SafetyReportStatus.DISMISSED -> R.string.safety_report_status_dismissed
}

private fun evidenceLabel(reference: ImageReference): String =
    reference.localUri ?: reference.remoteUrl ?: "Evidence"

private const val MAX_EVIDENCE = 3
