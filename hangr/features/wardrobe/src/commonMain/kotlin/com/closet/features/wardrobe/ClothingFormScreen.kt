package com.closet.features.wardrobe

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.closet.core.data.model.BrandEntity
import com.closet.core.data.model.CategoryEntity
import com.closet.core.data.model.ClothingStatus
import com.closet.core.data.model.ColorEntity
import com.closet.core.data.model.SubcategoryEntity
import com.closet.core.data.weather.WarmthLevel
import com.closet.core.ui.components.ResErrorSnackbarEffect
import com.closet.core.ui.format.currencySigns
import com.closet.core.ui.format.parseHexColor
import com.closet.core.ui.resources.Res as CoreRes
import com.closet.core.ui.resources.ic_symbol_add_a_photo
import com.closet.core.ui.util.IconMapper
import com.closet.features.wardrobe.resources.Res
import com.closet.features.wardrobe.resources.brand_management_manage_brands
import com.closet.features.wardrobe.resources.wardrobe_add_photo
import com.closet.features.wardrobe.resources.wardrobe_add_piece
import com.closet.features.wardrobe.resources.wardrobe_change_photo
import com.closet.features.wardrobe.resources.wardrobe_colors
import com.closet.features.wardrobe.resources.wardrobe_detail_purchased
import com.closet.features.wardrobe.resources.wardrobe_details
import com.closet.features.wardrobe.resources.wardrobe_discard_cancel
import com.closet.features.wardrobe.resources.wardrobe_discard_confirm
import com.closet.features.wardrobe.resources.wardrobe_discard_message
import com.closet.features.wardrobe.resources.wardrobe_discard_title
import com.closet.features.wardrobe.resources.wardrobe_downloading_model
import com.closet.features.wardrobe.resources.wardrobe_edit_piece
import com.closet.features.wardrobe.resources.wardrobe_field_category
import com.closet.features.wardrobe.resources.wardrobe_field_location
import com.closet.features.wardrobe.resources.wardrobe_field_name
import com.closet.features.wardrobe.resources.wardrobe_field_none
import com.closet.features.wardrobe.resources.wardrobe_field_notes
import com.closet.features.wardrobe.resources.wardrobe_field_price
import com.closet.features.wardrobe.resources.wardrobe_field_rain_ready
import com.closet.features.wardrobe.resources.wardrobe_field_size_system
import com.closet.features.wardrobe.resources.wardrobe_field_status
import com.closet.features.wardrobe.resources.wardrobe_field_subcategory
import com.closet.features.wardrobe.resources.wardrobe_field_warmth
import com.closet.features.wardrobe.resources.wardrobe_materials
import com.closet.features.wardrobe.resources.wardrobe_occasions
import com.closet.features.wardrobe.resources.wardrobe_patterns
import com.closet.features.wardrobe.resources.wardrobe_price_error
import com.closet.features.wardrobe.resources.wardrobe_remove_background
import com.closet.features.wardrobe.resources.wardrobe_revert_segmentation
import com.closet.features.wardrobe.resources.wardrobe_save
import com.closet.features.wardrobe.resources.wardrobe_seasons
import com.closet.features.wardrobe.resources.wardrobe_section_piece
import com.closet.features.wardrobe.resources.wardrobe_size
import com.closet.features.wardrobe.resources.wardrobe_subcategory_error
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import shared.ui.components.ConfirmDialog
import shared.ui.components.PinnedSaveBar
import shared.ui.components.SectionCard
import shared.ui.components.SubPageScaffold
import shared.ui.icons.AppIcons
import shared.ui.theme.Spacing

/**
 * Unified screen for adding or editing a clothing item.
 */
@Composable
fun ClothingFormScreen(
    onBackClick: () -> Unit,
    onManageBrands: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ClothingFormViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    val launchPhotoPicker = rememberPhotoPicker(viewModel::onImageSelected)

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                ClothingFormEvent.NavigateBack -> onBackClick()
                ClothingFormEvent.OpenImagePicker -> launchPhotoPicker()
            }
        }
    }

    ResErrorSnackbarEffect(
        errorRes = uiState.errorMessage,
        snackbarHostState = snackbarHostState,
        onErrorConsumed = viewModel::onErrorConsumed,
    )

    val handleBack = {
        if (uiState.isDirty) {
            showDiscardDialog = true
        } else {
            onBackClick()
        }
    }

    PlatformBackHandler(enabled = true, onBack = handleBack)

    if (showDiscardDialog) {
        ConfirmDialog(
            title = stringResource(Res.string.wardrobe_discard_title),
            text = stringResource(Res.string.wardrobe_discard_message),
            confirmText = stringResource(Res.string.wardrobe_discard_confirm),
            onConfirm = {
                // Closed either way: refused during a save, it would stay over the form if that fails.
                showDiscardDialog = false
                viewModel.cancel()
            },
            onDismiss = { showDiscardDialog = false },
            dismissText = stringResource(Res.string.wardrobe_discard_cancel),
        )
    }

    SubPageScaffold(
        title = stringResource(if (uiState.isEditMode) Res.string.wardrobe_edit_piece else Res.string.wardrobe_add_piece),
        onBack = handleBack,
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            PinnedSaveBar(
                saveText = stringResource(Res.string.wardrobe_save),
                enabled = uiState.canSave,
                onSave = {
                    // The keyboard would cover what is wrong when saving is refused.
                    focusManager.clearFocus()
                    viewModel.save()
                },
            )
        },
    ) { padding ->
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else {
            ClothingFormContent(
                uiState = uiState,
                onNameChange = viewModel::onNameChange,
                onBrandQueryChange = viewModel::onBrandQueryChange,
                onBrandSelect = viewModel::onBrandSelected,
                onManageBrands = onManageBrands,
                onCategorySelect = viewModel::onCategorySelected,
                onSubcategorySelect = viewModel::onSubcategorySelected,
                onSizeSystemSelected = viewModel::onSizeSystemSelected,
                onSizeValueSelected = viewModel::onSizeValueSelected,
                onPriceChange = viewModel::onPriceChange,
                onDateChange = viewModel::onDateChange,
                onLocationChange = viewModel::onLocationChange,
                onNotesChange = viewModel::onNotesChange,
                onStatusSelected = viewModel::onStatusSelected,
                onSeasonToggle = viewModel::onSeasonToggle,
                onOccasionToggle = viewModel::onOccasionToggle,
                onMaterialToggle = viewModel::onMaterialToggle,
                onPatternToggle = viewModel::onPatternToggle,
                onWarmthOverrideSelected = viewModel::onWarmthOverrideSelected,
                onRainReadyOverrideSelected = viewModel::onRainReadyOverrideSelected,
                onImageClick = launchPhotoPicker,
                onRemoveBackground = viewModel::removeBackground,
                onRevertSegmentation = viewModel::revertSegmentation,
                onColorToggle = viewModel::onColorToggle,
                modifier = Modifier.padding(padding),
            )
        }
    }
}

/** The form under its bar: the photo, the piece itself, and its details as rows that open a list. */
@Composable
internal fun ClothingFormContent(
    uiState: ClothingFormUiState,
    onNameChange: (String) -> Unit,
    onBrandQueryChange: (String) -> Unit,
    onBrandSelect: (BrandEntity) -> Unit,
    onManageBrands: () -> Unit,
    onCategorySelect: (CategoryEntity?) -> Unit,
    onSubcategorySelect: (SubcategoryEntity?) -> Unit,
    onSizeSystemSelected: (Long?) -> Unit,
    onSizeValueSelected: (Long?) -> Unit,
    onPriceChange: (String) -> Unit,
    onDateChange: (LocalDate?) -> Unit,
    onLocationChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onStatusSelected: (ClothingStatus) -> Unit,
    onSeasonToggle: (Long) -> Unit,
    onOccasionToggle: (Long) -> Unit,
    onMaterialToggle: (Long) -> Unit,
    onPatternToggle: (Long) -> Unit,
    onWarmthOverrideSelected: (WarmthLevel?) -> Unit,
    onRainReadyOverrideSelected: (Boolean?) -> Unit,
    onImageClick: () -> Unit,
    onRemoveBackground: () -> Unit,
    onRevertSegmentation: () -> Unit,
    onColorToggle: (ColorEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    var openList by rememberSaveable { mutableStateOf<FormList?>(null) }
    val open = { list: FormList -> openList = list }
    // Android can close the app with a list open and forget the category or size system it belonged to.
    LaunchedEffect(Unit) {
        val orphan = (openList == FormList.SUBCATEGORY && uiState.category == null) || (openList == FormList.SIZE && uiState.selectedSizeSystemId == null)
        if (orphan) openList = null
    }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = Spacing.screen, end = Spacing.screen, bottom = Spacing.screen),
        verticalArrangement = Arrangement.spacedBy(Spacing.screen),
    ) {
        PhotoRow(uiState, onImageClick, onRemoveBackground, onRevertSegmentation)

        SectionCard(stringResource(Res.string.wardrobe_section_piece)) {
            OutlinedTextField(
                value = uiState.name,
                onValueChange = onNameChange,
                label = { Text(stringResource(Res.string.wardrobe_field_name)) },
                modifier = Modifier.fillMaxWidth(),
                isError = uiState.isNameError,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.tight)) {
                BrandAutocompleteField(
                    query = uiState.brandQuery,
                    isPicked = uiState.selectedBrandId != null,
                    allBrands = uiState.allBrands,
                    onQueryChange = onBrandQueryChange,
                    onBrandSelect = onBrandSelect,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onManageBrands, modifier = Modifier.padding(top = Spacing.item)) {
                    Icon(AppIcons.Settings, contentDescription = stringResource(Res.string.brand_management_manage_brands))
                }
            }
            FormRow(
                stringResource(Res.string.wardrobe_field_category),
                listOfNotNull(uiState.category?.name, uiState.subcategory?.name).joinToString(" · "),
                onClick = { open(FormList.CATEGORY) },
                error = if (uiState.isSubcategoryError) stringResource(Res.string.wardrobe_subcategory_error) else null,
            )
        }

        DetailRows(uiState, open)

        SectionCard(stringResource(Res.string.wardrobe_detail_purchased)) {
            PurchaseDateRow(uiState.purchaseDate, onDateChange)
            val (before, after) = remember { currencySigns() }
            OutlinedTextField(
                value = uiState.price,
                onValueChange = onPriceChange,
                label = { Text(stringResource(Res.string.wardrobe_field_price)) },
                modifier = Modifier.fillMaxWidth(),
                prefix = if (before.isEmpty()) null else ({ Text(before) }),
                suffix = if (after.isEmpty()) null else ({ Text(after) }),
                isError = uiState.isPriceError,
                supportingText = if (uiState.isPriceError) {
                    { Text(stringResource(Res.string.wardrobe_price_error)) }
                } else {
                    null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            )
            OutlinedTextField(
                value = uiState.purchaseLocation,
                onValueChange = onLocationChange,
                label = { Text(stringResource(Res.string.wardrobe_field_location)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )
        }

        SectionCard(title = null) {
            OutlinedTextField(
                value = uiState.notes,
                onValueChange = onNotesChange,
                label = { Text(stringResource(Res.string.wardrobe_field_notes)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
            )
        }
    }

    val close = { openList = null }
    when (val list = openList) {
        null -> Unit

        FormList.COLORS -> {
            val current = uiState.selectedColors.map { it.id }.toSet()
            // The photo's colors may come in while the sheet is open: only what was changed in the sheet counts.
            val shown = rememberSaveable(saver = listSaver({ it.toList() }, { it.toSet() })) { current }
            MultiSelectSheet(
                title = stringResource(Res.string.wardrobe_colors),
                items = uiState.allColors.map { MultiSelectItem(it.id, it.name, it, colorHex = it.hex) },
                selectedIds = shown,
                onDismiss = close,
                onConfirm = { picked ->
                    val changed = changedIn(shown, picked.toSet(), current)
                    uiState.allColors.filter { it.id in changed }.forEach(onColorToggle)
                    close()
                },
            )
        }

        FormList.SEASONS -> TickSheet(
            Res.string.wardrobe_seasons,
            uiState.allSeasons.map { MultiSelectItem(it.id, it.name, Unit, icon = IconMapper.getIconResource(it.icon)) },
            uiState.selectedSeasonIds,
            onSeasonToggle,
            close,
        )

        FormList.OCCASIONS -> TickSheet(
            Res.string.wardrobe_occasions,
            uiState.allOccasions.map { MultiSelectItem(it.id, it.name, Unit, icon = IconMapper.getIconResource(it.icon)) },
            uiState.selectedOccasionIds,
            onOccasionToggle,
            close,
        )

        FormList.MATERIALS -> TickSheet(
            Res.string.wardrobe_materials,
            uiState.allMaterials.map { MultiSelectItem(it.id, it.name, Unit) },
            uiState.selectedMaterialIds,
            onMaterialToggle,
            close,
        )

        FormList.PATTERNS -> TickSheet(
            Res.string.wardrobe_patterns,
            uiState.allPatterns.map { MultiSelectItem(it.id, it.name, Unit, icon = IconMapper.getIconResource(it.icon)) },
            uiState.selectedPatternIds,
            onPatternToggle,
            close,
        )

        // One call for all of these, so that the sheet stays up from the category to its subcategories.
        else -> ChoiceSheet(
            title = stringResource(
                when (list) {
                    FormList.CATEGORY -> Res.string.wardrobe_field_category
                    FormList.SUBCATEGORY -> Res.string.wardrobe_field_subcategory
                    FormList.SIZE_SYSTEM -> Res.string.wardrobe_field_size_system
                    FormList.SIZE -> Res.string.wardrobe_size
                    FormList.WARMTH -> Res.string.wardrobe_field_warmth
                    FormList.RAIN_READY -> Res.string.wardrobe_field_rain_ready
                    else -> Res.string.wardrobe_field_status
                },
            ),
            choices = when (list) {
                FormList.CATEGORY -> listOf(Choice(stringResource(Res.string.wardrobe_field_none), uiState.category == null) { onCategorySelect(null) }) +
                    uiState.categories.map { category ->
                        val current = category.id == uiState.category?.id
                        // Its own category again keeps the subcategory until another one is tapped.
                        Choice(category.name, current, next = FormList.SUBCATEGORY) { if (!current) onCategorySelect(category) }
                    }

                FormList.SUBCATEGORY -> uiState.subcategories.map {
                    val current = it.id == uiState.subcategory?.id
                    // Another subcategory can change the size system; its own again changes nothing.
                    Choice(it.name, current) { if (!current) onSubcategorySelect(it) }
                }

                FormList.SIZE_SYSTEM ->
                    listOf(Choice(stringResource(Res.string.wardrobe_field_none), uiState.selectedSizeSystemId == null) { onSizeSystemSelected(null) }) +
                        uiState.sizeSystems.map { system ->
                            val current = system.id == uiState.selectedSizeSystemId
                            Choice(system.name, current, next = FormList.SIZE) { if (!current) onSizeSystemSelected(system.id) }
                        }

                FormList.SIZE ->
                    listOf(Choice(stringResource(Res.string.wardrobe_field_none), uiState.selectedSizeValueId == null) { onSizeValueSelected(null) }) +
                        uiState.sizeValues.map { Choice(it.value, it.id == uiState.selectedSizeValueId) { onSizeValueSelected(it.id) } }

                FormList.WARMTH -> listOf(Choice(warmthText(null, uiState.derivedWarmth), uiState.warmthOverride == null) { onWarmthOverrideSelected(null) }) +
                    WarmthLevel.entries.map { level ->
                        Choice(warmthText(level, uiState.derivedWarmth), level == uiState.warmthOverride) { onWarmthOverrideSelected(level) }
                    }

                FormList.RAIN_READY -> listOf(null, true, false).map { ready ->
                    Choice(rainReadyText(ready, uiState.derivedRainReady), ready == uiState.rainReadyOverride) { onRainReadyOverrideSelected(ready) }
                }

                else -> ClothingStatus.entries.map { Choice(it.label, it == uiState.status) { onStatusSelected(it) } }
            },
            onNext = { openList = it },
            onDismiss = close,
        )
    }
}

/** The lists the form's rows open. */
internal enum class FormList { CATEGORY, SUBCATEGORY, COLORS, SEASONS, OCCASIONS, MATERIALS, PATTERNS, SIZE_SYSTEM, SIZE, WARMTH, RAIN_READY, STATUS }

/** A small photo, and beside it what can be done with it. */
@Composable
private fun PhotoRow(uiState: ClothingFormUiState, onPick: () -> Unit, onRemoveBackground: () -> Unit, onRevert: () -> Unit) {
    val busy = uiState.isSegmenting || uiState.isDownloadingModel
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.screen), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(112.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (uiState.imagePath != null) {
                AsyncImage(
                    uiState.resolvedImagePath ?: uiState.imagePath,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().alpha(if (busy) 0.4f else 1f),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Icon(
                    painterResource(CoreRes.drawable.ic_symbol_add_a_photo),
                    contentDescription = null,
                    modifier = Modifier.size(40.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (busy) CircularProgressIndicator()
        }
        Column(Modifier.weight(1f)) {
            OutlinedButton(onClick = onPick, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(
                        if (uiState.imagePath ==
                            null
                        ) {
                            Res.string.wardrobe_add_photo
                        } else {
                            Res.string.wardrobe_change_photo
                        },
                    ),
                    textAlign = TextAlign.Center,
                )
            }
            when {
                uiState.isDownloadingModel -> Text(stringResource(Res.string.wardrobe_downloading_model), style = MaterialTheme.typography.bodySmall)

                busy -> Unit

                uiState.hasSegmentedImage -> if (uiState.resolvedOriginalImagePath != null) {
                    OutlinedButton(onClick = onRevert, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(Res.string.wardrobe_revert_segmentation), textAlign = TextAlign.Center)
                    }
                }

                uiState.isSegmentationSupported && uiState.resolvedImagePath != null -> OutlinedButton(
                    onClick = onRemoveBackground,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(Res.string.wardrobe_remove_background), textAlign = TextAlign.Center) }
            }
        }
    }
}

@Composable
private fun DetailRows(uiState: ClothingFormUiState, open: (FormList) -> Unit) {
    fun picked(all: List<Pair<Long, String>>, ids: Set<Long>) = all.filter { it.first in ids }.joinToString { it.second }
    SectionCard(stringResource(Res.string.wardrobe_details)) {
        FormRow(
            stringResource(Res.string.wardrobe_colors),
            uiState.selectedColors.joinToString { it.name },
            onClick = { open(FormList.COLORS) },
            dots = uiState.selectedColors.mapNotNull { parseHexColor(it.hex) },
        )
        FormRow(
            stringResource(Res.string.wardrobe_seasons),
            picked(uiState.allSeasons.map { it.id to it.name }, uiState.selectedSeasonIds),
            onClick = { open(FormList.SEASONS) },
        )
        FormRow(
            stringResource(Res.string.wardrobe_occasions),
            picked(uiState.allOccasions.map { it.id to it.name }, uiState.selectedOccasionIds),
            onClick = { open(FormList.OCCASIONS) },
        )
        FormRow(
            stringResource(Res.string.wardrobe_materials),
            picked(uiState.allMaterials.map { it.id to it.name }, uiState.selectedMaterialIds),
            onClick = { open(FormList.MATERIALS) },
        )
        FormRow(
            stringResource(Res.string.wardrobe_patterns),
            picked(uiState.allPatterns.map { it.id to it.name }, uiState.selectedPatternIds),
            onClick = { open(FormList.PATTERNS) },
        )
        FormRow(
            stringResource(Res.string.wardrobe_field_size_system),
            uiState.sizeSystems.find { it.id == uiState.selectedSizeSystemId }?.name.orEmpty(),
            onClick = { open(FormList.SIZE_SYSTEM) },
        )
        if (uiState.selectedSizeSystemId != null && uiState.sizeValues.isNotEmpty()) {
            FormRow(
                stringResource(Res.string.wardrobe_size),
                uiState.sizeValues.find { it.id == uiState.selectedSizeValueId }?.value.orEmpty(),
                onClick = { open(FormList.SIZE) },
            )
        }
        // Auto shows what the category, subcategory and materials come to.
        FormRow(
            stringResource(Res.string.wardrobe_field_warmth),
            warmthText(uiState.warmthOverride, uiState.derivedWarmth),
            onClick = { open(FormList.WARMTH) },
        )
        FormRow(
            stringResource(Res.string.wardrobe_field_rain_ready),
            rainReadyText(uiState.rainReadyOverride, uiState.derivedRainReady),
            onClick = { open(FormList.RAIN_READY) },
        )
        // A new piece is always in the closet.
        if (uiState.isEditMode) FormRow(stringResource(Res.string.wardrobe_field_status), uiState.status.label, onClick = { open(FormList.STATUS) })
    }
}

/** What to toggle in [current] for what was ticked or unticked in a list that opened on [shown] and closed on [picked]. */
internal fun changedIn(shown: Set<Long>, picked: Set<Long>, current: Set<Long>): Set<Long> =
    ((picked - shown) - current) + ((shown - picked) intersect current)
