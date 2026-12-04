package com.sharemeal.app.feature.donation

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.sharemeal.app.core.validation.DonationField
import com.sharemeal.app.R
import com.sharemeal.app.core.media.ImageReference
import com.sharemeal.app.core.ui.Spacing
import com.sharemeal.app.core.ui.components.FeedbackBanner
import com.sharemeal.app.core.ui.components.FeedbackType
import com.sharemeal.app.core.ui.components.ShareMealTextField
import com.sharemeal.app.core.ui.components.ShareMealTopAppBar
import com.sharemeal.app.core.ui.labelRes
import com.sharemeal.app.domain.model.DonationQuantityUnit
import com.sharemeal.app.domain.model.FoodCategory
import com.sharemeal.app.domain.model.FoodClassification
import com.sharemeal.app.ui.theme.BorderColor
import com.sharemeal.app.ui.theme.LightGreen
import com.sharemeal.app.ui.theme.PrimaryForestGreen
import java.util.Calendar
import java.util.Date

@Composable
fun FoodDonationScreen(
    onBack: () -> Unit,
    onPublished: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DonationFormViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val form = state.form

    var imageReplaceIndex by remember { mutableIntStateOf(-1) }

    val addSingleImagePicker = rememberLauncherForActivityResult(
        contract = PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onImagesSelected(listOf(uri.toString()))
        }
    }

    val addImagesPicker = rememberLauncherForActivityResult(
        contract = PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.onImagesSelected(uris.map { it.toString() })
        }
    }

    val replaceImagePicker = rememberLauncherForActivityResult(
        contract = PickVisualMedia()
    ) { uri ->
        if (uri != null && imageReplaceIndex >= 0) {
            viewModel.onImageReplaced(imageReplaceIndex, uri.toString())
            imageReplaceIndex = -1
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            if (event is DonationFormEvent.Published) {
                onPublished()
            }
        }
    }

    val categoryOptions = FoodCategory.entries.map {
        DropdownOption(it, stringResource(it.labelRes()))
    }
    val quantityUnitOptions = DonationQuantityUnit.entries.map {
        DropdownOption(it, stringResource(it.labelRes()))
    }
    val classificationOptions = FoodClassification.entries.map {
        DropdownOption(it, stringResource(it.labelRes()))
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            ShareMealTopAppBar(
                title = stringResource(R.string.donation_screen_title),
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = Spacing.lg,
                end = Spacing.lg,
                top = Spacing.md,
                bottom = 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    border = BorderStroke(1.dp, PrimaryForestGreen)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "⚡ Quick Repeat Template",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryForestGreen
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Prefill form instantly from your last donation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.Black.copy(alpha = 0.7f)
                            )
                        }
                        Spacer(modifier = Modifier.width(Spacing.md))
                        Button(
                            onClick = viewModel::loadLastDonationAsTemplate,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryForestGreen)
                        ) {
                            Text(
                                text = "Use Template",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            if (state.fieldErrors.isNotEmpty()) {
                item {
                    FeedbackBanner(
                        message = stringResource(R.string.donation_error_validation_summary),
                        type = FeedbackType.ERROR
                    )
                }
            }

            state.errorMessageRes?.let { messageRes ->
                item {
                    FeedbackBanner(
                        message = stringResource(messageRes),
                        type = FeedbackType.ERROR
                    )
                }
            }

            val assessment = viewModel.safetyAssessment()
            if (assessment.hasWarnings) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(Spacing.lg)) {
                            Text(
                                text = stringResource(R.string.food_safety_warning_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(Spacing.xs))
                            assessment.warnings.forEach { warning ->
                                Text(
                                    text = "• ${warning.message}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Spacer(modifier = Modifier.height(Spacing.xs))
                            Text(
                                text = stringResource(R.string.food_safety_disclaimer),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // SECTION 1: FOOD DETAILS & MEDIA (White Card Container)
            item {
                FormCard(sectionTitle = "1. Food Details & Media") {
                    ShareMealTextField(
                        value = form.title,
                        onValueChange = { viewModel.onFieldChange(DonationField.TITLE, it) },
                        label = stringResource(R.string.donation_field_title),
                        leadingIcon = Icons.Rounded.Restaurant,
                        isError = state.fieldErrors.containsKey(DonationField.TITLE),
                        errorMessage = fieldError(state.fieldErrors, DonationField.TITLE),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        enabled = !state.isPublishing
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    ShareMealTextField(
                        value = form.description,
                        onValueChange = { viewModel.onFieldChange(DonationField.DESCRIPTION, it) },
                        label = stringResource(R.string.donation_field_description),
                        isError = state.fieldErrors.containsKey(DonationField.DESCRIPTION),
                        errorMessage = fieldError(state.fieldErrors, DonationField.DESCRIPTION),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        singleLine = false,
                        minLines = 3,
                        enabled = !state.isPublishing
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    DonationDropdown(
                        label = stringResource(R.string.donation_field_category),
                        options = categoryOptions,
                        selected = form.category,
                        onSelect = viewModel::onCategoryChange,
                        leadingIcon = Icons.Rounded.Category,
                        errorMessage = fieldError(state.fieldErrors, DonationField.CATEGORY),
                        enabled = !state.isPublishing
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    DonationImageManager(
                        images = form.images,
                        maxImages = DonationFormViewModel.MAX_IMAGES,
                        displayUri = viewModel::imageDisplayUri,
                        onAdd = {
                            val remaining = DonationFormViewModel.MAX_IMAGES - form.images.size
                            if (remaining == 1) addSingleImagePicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                            else addImagesPicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                        },
                        onReplace = { index ->
                            imageReplaceIndex = index
                            replaceImagePicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                        },
                        onRemove = viewModel::onImageRemoved,
                        enabled = !state.isPublishing
                    )
                }
            }

            // SECTION 2: QUANTITY & CLASSIFICATION (White Card Container)
            item {
                FormCard(sectionTitle = "2. Quantity & Classification") {
                    ShareMealTextField(
                        value = form.quantity,
                        onValueChange = { viewModel.onFieldChange(DonationField.QUANTITY, it) },
                        label = stringResource(R.string.donation_field_quantity),
                        leadingIcon = Icons.Rounded.Scale,
                        isError = state.fieldErrors.containsKey(DonationField.QUANTITY),
                        errorMessage = fieldError(state.fieldErrors, DonationField.QUANTITY),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Next
                        ),
                        enabled = !state.isPublishing
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    DonationDropdown(
                        label = stringResource(R.string.donation_field_quantity_unit),
                        options = quantityUnitOptions,
                        selected = form.quantityUnit,
                        onSelect = viewModel::onQuantityUnitChange,
                        leadingIcon = Icons.Rounded.Scale,
                        errorMessage = fieldError(state.fieldErrors, DonationField.QUANTITY_UNIT),
                        enabled = !state.isPublishing
                    )
                    if (form.quantityUnit == DonationQuantityUnit.OTHER) {
                        Spacer(modifier = Modifier.height(Spacing.md))
                        ShareMealTextField(
                            value = form.customQuantityUnit,
                            onValueChange = {
                                viewModel.onFieldChange(DonationField.CUSTOM_QUANTITY_UNIT, it)
                            },
                            label = stringResource(R.string.donation_field_custom_unit),
                            isError = state.fieldErrors.containsKey(DonationField.CUSTOM_QUANTITY_UNIT),
                            errorMessage = fieldError(state.fieldErrors, DonationField.CUSTOM_QUANTITY_UNIT),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            enabled = !state.isPublishing
                        )
                    }
                    Spacer(modifier = Modifier.height(Spacing.md))
                    DonationDropdown(
                        label = stringResource(R.string.donation_section_classification),
                        options = classificationOptions,
                        selected = form.classification,
                        onSelect = viewModel::onClassificationChange,
                        leadingIcon = Icons.Rounded.Restaurant,
                        errorMessage = fieldError(state.fieldErrors, DonationField.CLASSIFICATION),
                        enabled = !state.isPublishing
                    )
                }
            }

            // SECTION 3: PREPARATION & SAFETY INFORMATION (White Card Container)
            item {
                FormCard(sectionTitle = "3. Preparation & Safety") {
                    DonationPickerField(
                        label = stringResource(R.string.donation_field_preparation_date),
                        value = form.preparationDateMillis?.let(::formatDate),
                        placeholder = stringResource(R.string.donation_select_date),
                        leadingIcon = Icons.Rounded.CalendarMonth,
                        onClick = {
                            showDatePicker(
                                context = context,
                                initialMillis = form.preparationDateMillis,
                                onDateSelected = viewModel::onPreparationDateSelected
                            )
                        },
                        errorMessage = fieldError(state.fieldErrors, DonationField.PREPARATION_DATE),
                        enabled = !state.isPublishing
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    DonationPickerField(
                        label = stringResource(R.string.donation_field_preparation_time),
                        value = form.preparationTimeMinutes?.let { formatTime(context, it) },
                        placeholder = stringResource(R.string.donation_select_time),
                        leadingIcon = Icons.Rounded.AccessTime,
                        onClick = {
                            showTimePicker(
                                context = context,
                                initialMinutes = form.preparationTimeMinutes,
                                onTimeSelected = viewModel::onPreparationTimeSelected
                            )
                        },
                        errorMessage = fieldError(state.fieldErrors, DonationField.PREPARATION_TIME),
                        enabled = !state.isPublishing
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    DonationPickerField(
                        label = stringResource(R.string.donation_field_pickup_start),
                        value = form.pickupStartMinutes?.let { formatTime(context, it) },
                        placeholder = stringResource(R.string.donation_select_time),
                        leadingIcon = Icons.Rounded.Schedule,
                        onClick = {
                            showTimePicker(
                                context = context,
                                initialMinutes = form.pickupStartMinutes,
                                onTimeSelected = viewModel::onPickupStartSelected
                            )
                        },
                        errorMessage = fieldError(state.fieldErrors, DonationField.PICKUP_START),
                        enabled = !state.isPublishing
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    DonationPickerField(
                        label = stringResource(R.string.donation_field_pickup_deadline),
                        value = form.pickupDeadlineMinutes?.let { formatTime(context, it) },
                        placeholder = stringResource(R.string.donation_select_time),
                        leadingIcon = Icons.Rounded.Alarm,
                        onClick = {
                            showTimePicker(
                                context = context,
                                initialMinutes = form.pickupDeadlineMinutes,
                                onTimeSelected = viewModel::onPickupDeadlineSelected
                            )
                        },
                        errorMessage = fieldError(state.fieldErrors, DonationField.PICKUP_DEADLINE),
                        enabled = !state.isPublishing
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    ShareMealTextField(
                        value = form.storageConditions,
                        onValueChange = {
                            viewModel.onFieldChange(DonationField.STORAGE_CONDITIONS, it)
                        },
                        label = stringResource(R.string.donation_field_storage),
                        isError = state.fieldErrors.containsKey(DonationField.STORAGE_CONDITIONS),
                        errorMessage = fieldError(state.fieldErrors, DonationField.STORAGE_CONDITIONS),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        singleLine = false,
                        minLines = 2,
                        enabled = !state.isPublishing
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    ShareMealTextField(
                        value = form.packaging,
                        onValueChange = { viewModel.onFieldChange(DonationField.PACKAGING, it) },
                        label = stringResource(R.string.donation_field_packaging),
                        isError = state.fieldErrors.containsKey(DonationField.PACKAGING),
                        errorMessage = fieldError(state.fieldErrors, DonationField.PACKAGING),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        singleLine = false,
                        minLines = 2,
                        enabled = !state.isPublishing
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    ShareMealTextField(
                        value = form.allergenInformation,
                        onValueChange = { viewModel.onFieldChange(DonationField.ALLERGENS, it) },
                        label = stringResource(R.string.donation_field_allergens),
                        isError = state.fieldErrors.containsKey(DonationField.ALLERGENS),
                        errorMessage = fieldError(state.fieldErrors, DonationField.ALLERGENS),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        enabled = !state.isPublishing
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    ConditionDeclaration(
                        checked = form.conditionDeclared,
                        onCheckedChange = viewModel::onConditionDeclaredChange,
                        errorMessage = fieldError(state.fieldErrors, DonationField.CONDITION_DECLARATION),
                        enabled = !state.isPublishing
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    EmergencyUrgentToggle(
                        checked = form.isUrgent,
                        onCheckedChange = viewModel::onUrgentToggle,
                        enabled = !state.isPublishing
                    )
                }
            }

            // SECTION 4: PICKUP LOCATION & CONTACT (White Card Container)
            item {
                FormCard(sectionTitle = "4. Pickup Location & Contact") {
                    ShareMealTextField(
                        value = form.pickupAddress,
                        onValueChange = { viewModel.onFieldChange(DonationField.PICKUP_ADDRESS, it) },
                        label = stringResource(R.string.donation_field_pickup_address),
                        leadingIcon = Icons.Rounded.Place,
                        isError = state.fieldErrors.containsKey(DonationField.PICKUP_ADDRESS),
                        errorMessage = fieldError(state.fieldErrors, DonationField.PICKUP_ADDRESS),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        singleLine = false,
                        minLines = 2,
                        enabled = !state.isPublishing
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    ShareMealTextField(
                        value = form.city,
                        onValueChange = { viewModel.onFieldChange(DonationField.CITY, it) },
                        label = stringResource(R.string.field_city),
                        isError = state.fieldErrors.containsKey(DonationField.CITY),
                        errorMessage = fieldError(state.fieldErrors, DonationField.CITY),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        enabled = !state.isPublishing
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    ShareMealTextField(
                        value = form.state,
                        onValueChange = { viewModel.onFieldChange(DonationField.STATE, it) },
                        label = stringResource(R.string.field_state),
                        isError = state.fieldErrors.containsKey(DonationField.STATE),
                        errorMessage = fieldError(state.fieldErrors, DonationField.STATE),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        enabled = !state.isPublishing
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    ShareMealTextField(
                        value = form.pinCode,
                        onValueChange = { viewModel.onFieldChange(DonationField.PIN_CODE, it) },
                        label = stringResource(R.string.field_pin_code),
                        isError = state.fieldErrors.containsKey(DonationField.PIN_CODE),
                        errorMessage = fieldError(state.fieldErrors, DonationField.PIN_CODE),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Next
                        ),
                        enabled = !state.isPublishing
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    ShareMealTextField(
                        value = form.contactPerson,
                        onValueChange = { viewModel.onFieldChange(DonationField.CONTACT_PERSON, it) },
                        label = stringResource(R.string.field_contact_person),
                        leadingIcon = Icons.Rounded.Person,
                        isError = state.fieldErrors.containsKey(DonationField.CONTACT_PERSON),
                        errorMessage = fieldError(state.fieldErrors, DonationField.CONTACT_PERSON),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        enabled = !state.isPublishing
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    ShareMealTextField(
                        value = form.contactPhone,
                        onValueChange = { viewModel.onFieldChange(DonationField.CONTACT_PHONE, it) },
                        label = stringResource(R.string.donation_field_contact_phone),
                        leadingIcon = Icons.Rounded.Phone,
                        isError = state.fieldErrors.containsKey(DonationField.CONTACT_PHONE),
                        errorMessage = fieldError(state.fieldErrors, DonationField.CONTACT_PHONE),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Phone,
                            imeAction = ImeAction.Next
                        ),
                        enabled = !state.isPublishing
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    ShareMealTextField(
                        value = form.specialInstructions,
                        onValueChange = viewModel::onSpecialInstructionsChange,
                        label = stringResource(R.string.donation_field_special_instructions),
                        placeholder = stringResource(R.string.donation_field_special_instructions_placeholder),
                        leadingIcon = Icons.Rounded.Info,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        singleLine = false,
                        minLines = 2,
                        enabled = !state.isPublishing
                    )
                }
            }

            // Action Buttons
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md)
                ) {
                    OutlinedButton(
                        onClick = viewModel::saveDraft,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp),
                        shape = RoundedCornerShape(14.dp),
                        enabled = !state.isPublishing,
                        border = BorderStroke(1.dp, PrimaryForestGreen)
                    ) {
                        Text(
                            text = stringResource(R.string.donation_save_draft),
                            style = MaterialTheme.typography.labelLarge,
                            color = PrimaryForestGreen
                        )
                    }
                    Button(
                        onClick = viewModel::publishDonation,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp),
                        shape = RoundedCornerShape(14.dp),
                        enabled = !state.isPublishing,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryForestGreen)
                    ) {
                        if (state.isPublishing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.donation_publish),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            item {
                state.draftMessageRes?.let { messageRes ->
                    Text(
                        text = stringResource(messageRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = PrimaryForestGreen,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun FormCard(
    sectionTitle: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        border = BorderStroke(1.dp, BorderColor)
    ) {
        Column(
            modifier = Modifier.padding(Spacing.lg)
        ) {
            Text(
                text = sectionTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = PrimaryForestGreen
            )
            Spacer(modifier = Modifier.height(Spacing.md))
            content()
        }
    }
}

@Composable
private fun fieldError(errors: Map<DonationField, Int>, field: DonationField): String? =
    errors[field]?.let { stringResource(it) }

@Composable
private fun <T> DonationDropdown(
    label: String,
    options: List<DropdownOption<T>>,
    selected: T?,
    onSelect: (T) -> Unit,
    leadingIcon: ImageVector,
    errorMessage: String?,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.value == selected }?.label
        ?: stringResource(R.string.donation_select_option)

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (errorMessage != null) {
                MaterialTheme.colorScheme.error
            } else {
                Color.Black
            },
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(Spacing.xs))
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color.Black),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black
                )
            ) {
                Icon(imageVector = leadingIcon, contentDescription = null, tint = Color.Black)
                Spacer(modifier = Modifier.width(Spacing.sm))
                Text(
                    text = selectedLabel,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.Black,
                    modifier = Modifier.weight(1f)
                )
                Icon(imageVector = Icons.Rounded.ArrowDropDown, contentDescription = null, tint = Color.Black)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(text = option.label) },
                        onClick = {
                            onSelect(option.value)
                            expanded = false
                        }
                    )
                }
            }
        }
        if (errorMessage != null) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = Spacing.sm, top = Spacing.xs)
            )
        }
    }
}

@Composable
private fun DonationPickerField(
    label: String,
    value: String?,
    placeholder: String,
    leadingIcon: ImageVector,
    onClick: () -> Unit,
    errorMessage: String?,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (errorMessage != null) {
                MaterialTheme.colorScheme.error
            } else {
                Color.Black
            },
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(Spacing.xs))
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Color.Black),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color.White,
                contentColor = Color.Black
            )
        ) {
            Icon(imageVector = leadingIcon, contentDescription = null, tint = Color.Black)
            Spacer(modifier = Modifier.width(Spacing.sm))
            Text(
                text = value ?: placeholder,
                style = MaterialTheme.typography.bodyLarge,
                color = if (value == null) {
                    Color.Black.copy(alpha = 0.5f)
                } else {
                    Color.Black
                },
                modifier = Modifier.weight(1f)
            )
            Icon(imageVector = Icons.Rounded.ArrowDropDown, contentDescription = null, tint = Color.Black)
        }
        if (errorMessage != null) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = Spacing.sm, top = Spacing.xs)
            )
        }
    }
}

@Composable
private fun DonationImageManager(
    images: List<ImageReference>,
    maxImages: Int,
    displayUri: (ImageReference) -> String,
    onAdd: () -> Unit,
    onReplace: (Int) -> Unit,
    onRemove: (String) -> Unit,
    enabled: Boolean
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Food Images",
            style = MaterialTheme.typography.labelLarge,
            color = Color.Black,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(Spacing.xs))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            itemsIndexed(images) { index, image ->
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(LightGreen)
                ) {
                    AsyncImage(
                        model = displayUri(image),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color.Black.copy(alpha = 0.6f),
                            modifier = Modifier
                                .size(24.dp)
                                .clickable { onReplace(index) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.PhotoCamera,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color.Black.copy(alpha = 0.6f),
                            modifier = Modifier
                                .size(24.dp)
                                .clickable { onRemove(image.id) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "×",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            if (images.size < maxImages) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, Color.Black),
                        modifier = Modifier
                            .size(80.dp)
                            .clickable(enabled = enabled, onClick = onAdd)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = Color.Black
                            )
                            Text(
                                text = "Add",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.Black
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConditionDeclaration(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    errorMessage: String?,
    enabled: Boolean
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.White,
            border = BorderStroke(1.dp, Color.Black)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    enabled = enabled
                )
                Spacer(modifier = Modifier.width(Spacing.sm))
                Text(
                    text = stringResource(R.string.donation_condition_declaration),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.Black,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (errorMessage != null) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = Spacing.sm, top = Spacing.xs)
            )
        }
    }
}

@Composable
private fun EmergencyUrgentToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (checked) Color(0xFFFEE2E2) else Color.White,
        border = BorderStroke(1.dp, if (checked) Color(0xFFDC2626) else Color.Black)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled
            )
            Spacer(modifier = Modifier.width(Spacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "🚨 Emergency Urgent Pickup (Perishable in 1 Hour)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (checked) Color(0xFF991B1B) else Color.Black
                )
                Text(
                    text = "Pins this donation to the top of the discovery feed with an urgent badge.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Black.copy(alpha = 0.7f)
                )
            }
        }
    }
}

data class DropdownOption<T>(
    val value: T,
    val label: String
)

private fun formatDate(millis: Long): String =
    android.text.format.DateFormat.format("dd MMM yyyy", Date(millis)).toString()

private fun formatTime(context: Context, minutes: Int): String {
    val is24Hour = DateFormat.is24HourFormat(context)
    val hour = minutes / 60
    val minute = minutes % 60
    return if (is24Hour) {
        String.format(
            java.util.Locale.US,
            "%02d:%02d",
            hour,
            minute
        )
    } else {
        val amPm = if (hour < 12) "AM" else "PM"
        val formattedHour = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        String.format(
            java.util.Locale.US,
            "%d:%02d %s",
            formattedHour,
            minute,
            amPm
        )
    }
}

private fun showDatePicker(
    context: Context,
    initialMillis: Long?,
    onDateSelected: (Long) -> Unit
) {
    val calendar = Calendar.getInstance().apply {
        if (initialMillis != null) timeInMillis = initialMillis
    }
    DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            val selected = Calendar.getInstance().apply {
                set(year, month, dayOfMonth, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            onDateSelected(selected)
        },
        calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH),
        calendar.get(Calendar.DAY_OF_MONTH)
    ).show()
}

private fun showTimePicker(
    context: Context,
    initialMinutes: Int?,
    onTimeSelected: (Int) -> Unit
) {
    val initial = initialMinutes ?: (8 * 60)
    TimePickerDialog(
        context,
        { _, hourOfDay, minute ->
            onTimeSelected(hourOfDay * 60 + minute)
        },
        initial / 60,
        initial % 60,
        false
    ).show()
}
