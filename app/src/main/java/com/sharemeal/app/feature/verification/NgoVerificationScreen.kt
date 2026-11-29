package com.sharemeal.app.feature.verification

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sharemeal.app.R
import com.sharemeal.app.core.media.ImageReference
import com.sharemeal.app.core.ui.Spacing
import com.sharemeal.app.core.ui.components.FeedbackBanner
import com.sharemeal.app.core.ui.components.FeedbackType
import com.sharemeal.app.core.ui.components.InfoBanner
import com.sharemeal.app.core.ui.components.LoadingState
import com.sharemeal.app.core.ui.components.ShareMealButton
import com.sharemeal.app.core.ui.components.ShareMealOutlinedButton
import com.sharemeal.app.core.ui.components.ShareMealTopAppBar
import com.sharemeal.app.domain.model.NgoVerificationStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NgoVerificationScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NgoVerificationViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val documentPicker = rememberLauncherForActivityResult(
        contract = PickMultipleVisualMedia(MAX_DOCUMENTS)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.onDocumentsSelected(uris.map { it.toString() })
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            ShareMealTopAppBar(
                title = stringResource(R.string.verification_screen_title),
                onBack = onBack
            )
        }
    ) { innerPadding ->
        when {
            state.isLoading -> LoadingState(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                message = stringResource(R.string.profile_loading)
            )

            else -> Column(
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

                state.status?.let { status ->
                    VerificationStatusCard(
                        status = status,
                        rejectionReason = state.user?.ngoProfile?.verificationRejectionReason
                    )
                }

                OutlinedTextField(
                    value = state.documentInfo,
                    onValueChange = viewModel::onDocumentInfoChange,
                    label = { Text(text = stringResource(R.string.verification_document_info_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )

                Text(
                    text = stringResource(R.string.verification_documents_label),
                    style = MaterialTheme.typography.titleMedium
                )
                state.documents.forEachIndexed { index, document ->
                    DocumentRow(
                        document = document,
                        index = index,
                        onRemove = { viewModel.onDocumentRemoved(document) }
                    )
                }
                Spacer(modifier = Modifier.height(Spacing.xs))
                ShareMealOutlinedButton(
                    text = stringResource(R.string.verification_add_documents),
                    onClick = {
                        documentPicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                    },
                    enabled = state.documents.size < MAX_DOCUMENTS
                )

                InfoBanner(message = stringResource(R.string.verification_no_admin_note))

                ShareMealButton(
                    text = stringResource(
                        if (state.canResubmit) {
                            R.string.profile_verification_resubmit
                        } else {
                            R.string.verification_submit_action
                        }
                    ),
                    onClick = viewModel::submit,
                    isLoading = state.isSubmitting,
                    enabled = state.canResubmit
                )
            }
        }
    }
}

@Composable
private fun VerificationStatusCard(
    status: NgoVerificationStatus,
    rejectionReason: String?
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (status == NgoVerificationStatus.VERIFIED) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.tertiaryContainer
            }
        )
    ) {
        Column(modifier = Modifier.padding(Spacing.md)) {
            Text(
                text = stringResource(R.string.profile_verification_section),
                style = MaterialTheme.typography.labelMedium
            )
            Text(
                text = verificationStatusLabel(status),
                style = MaterialTheme.typography.titleMedium
            )
            rejectionReason?.takeIf { it.isNotBlank() }?.let { reason ->
                Spacer(modifier = Modifier.height(Spacing.sm))
                Text(
                    text = stringResource(R.string.profile_verification_rejection_reason),
                    style = MaterialTheme.typography.labelSmall
                )
                Text(text = reason, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun DocumentRow(
    document: ImageReference,
    index: Int,
    onRemove: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        Text(
            text = document.localUri ?: document.remoteUrl ?: "Document ${index + 1}",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.verification_remove_document)
            )
        }
    }
}

@Composable
private fun verificationStatusLabel(status: NgoVerificationStatus): String = when (status) {
    NgoVerificationStatus.NOT_SUBMITTED -> stringResource(R.string.verification_not_submitted)
    NgoVerificationStatus.PENDING -> stringResource(R.string.verification_pending)
    NgoVerificationStatus.UNDER_REVIEW -> stringResource(R.string.verification_under_review)
    NgoVerificationStatus.VERIFIED -> stringResource(R.string.verification_verified)
    NgoVerificationStatus.REJECTED -> stringResource(R.string.verification_rejected)
    NgoVerificationStatus.SUSPENDED -> stringResource(R.string.verification_suspended)
}

private const val MAX_DOCUMENTS = 5
