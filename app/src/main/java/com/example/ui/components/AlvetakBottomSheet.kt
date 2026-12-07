package com.example.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.DatePickerColors
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.GnuCashDarkBg
import com.example.ui.theme.GnuCashDarkCard
import com.example.ui.theme.GnuCashDarkCardElevated
import com.example.ui.theme.GnuCashDarkDivider
import com.example.ui.theme.GnuCashDarkDrawer
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.GnuCashOrange

/**
 * Unified, scrollable, IME-aware ModalBottomSheet for Alvetak Ledger.
 * Ensures every modal across the app slides smoothly from the bottom, supports
 * vertical scrolling when keyboard is open or content is tall, and matches the
 * GnuCash Dark Charcoal + Forest Green + Amber Orange visual language.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlvetakBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    titleIcon: ImageVector? = null,
    titleIconTint: Color = MaterialTheme.colorScheme.primary,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    scrollable: Boolean = true,
    headerAction: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = cs.surfaceContainerLow,
        contentColor = cs.onSurface,
        scrimColor = Color.Black.copy(alpha = 0.56f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        tonalElevation = 0.dp,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                width = 40.dp,
                height = 4.dp,
                color = cs.outlineVariant
            )
        },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = AlvetakMotion.gentleSizeSpring())
                .navigationBarsPadding()
                .imePadding()
        ) {
            if (!title.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (titleIcon != null) {
                        Icon(
                            imageVector = titleIcon,
                            contentDescription = null,
                            tint = titleIconTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            color = cs.onSurface,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                color = cs.onSurfaceVariant,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (headerAction != null) {
                        headerAction()
                    }
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismissRequest()
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .tactilePress(0.90f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = cs.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(color = cs.outlineVariant, thickness = 0.75.dp)
            }

            if (scrollable) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content
                )
            }

            if (footer != null) {
                HorizontalDivider(color = cs.outlineVariant, thickness = 0.75.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    footer()
                }
            } else {
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

/**
 * Consistent theme-aware Emerald palette for Material 3 DatePicker & DateRangePicker.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun alvetakDatePickerColors(): DatePickerColors {
    val cs = MaterialTheme.colorScheme
    return DatePickerDefaults.colors(
        containerColor = cs.surfaceContainerHigh,
        titleContentColor = cs.primary,
        headlineContentColor = cs.onSurface,
        weekdayContentColor = cs.onSurfaceVariant,
        subheadContentColor = cs.onSurfaceVariant,
        navigationContentColor = cs.onSurface,
        yearContentColor = cs.onSurface,
        currentYearContentColor = cs.primary,
        selectedYearContentColor = Color.White,
        selectedYearContainerColor = GnuCashGreen,
        dayContentColor = cs.onSurface,
        disabledDayContentColor = cs.onSurfaceVariant.copy(alpha = 0.4f),
        selectedDayContentColor = Color.White,
        selectedDayContainerColor = GnuCashGreen,
        todayContentColor = cs.primary,
        todayDateBorderColor = cs.primary,
        dayInSelectionRangeContainerColor = cs.primaryContainer,
        dayInSelectionRangeContentColor = cs.onPrimaryContainer,
        dividerColor = cs.outlineVariant
    )
}

/**
 * Shared theme-aware container helpers for dialogs and sheet inset surfaces.
 */
val AlvetakDialogSurface: Color
    @Composable get() = MaterialTheme.colorScheme.surfaceContainerHigh
val AlvetakSheetInsetSurface: Color
    @Composable get() = MaterialTheme.colorScheme.surfaceContainer
val AlvetakCanvasBg: Color
    @Composable get() = MaterialTheme.colorScheme.background
