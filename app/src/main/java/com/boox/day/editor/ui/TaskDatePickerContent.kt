package com.boox.day.editor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import com.boox.day.ui.noRippleClickable
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.boox.day.data.datastore.AppSettings
import com.boox.day.data.datastore.GlobalAppSettings
import com.boox.day.ui.theme.EInkTheme
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Calendar
import java.util.Locale

/**
 * Shared date picker content for task management dialogs (Move/Copy).
 *
 * This composable provides a reusable calendar picker with:
 * - Month/year navigation
 * - Touch-friendly day cells (40dp)
 * - Visual distinction for today, current date, and selected date
 *
 * Used by MoveTaskDialog (individual task) and TaskOperationDialog (bulk actions).
 *
 * @param currentDate The task's current date (yyyy-MM-dd format) - shown as disabled
 * @param selectedDate Currently selected target date, or null if none selected
 * @param onDateSelected Callback when user taps a valid date
 */
@Composable
fun TaskDatePickerContent(
    currentDate: String,
    selectedDate: String?,
    onDateSelected: (String) -> Unit
) {
    val theme = EInkTheme.TaskDatePickerDialog
    val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val monthYearFormat = SimpleDateFormat("MMMM yyyy", Locale.US)

    val initialCalendar = remember {
        Calendar.getInstance().apply {
            try {
                time = dateFormat.parse(currentDate) ?: time
            } catch (e: Exception) { }
        }
    }

    var displayedYear by remember { mutableStateOf(initialCalendar.get(Calendar.YEAR)) }
    var displayedMonth by remember { mutableStateOf(initialCalendar.get(Calendar.MONTH)) }

    LaunchedEffect(selectedDate) {
        if (selectedDate != null) {
            runCatching { LocalDate.parse(selectedDate) }.getOrNull()?.let { picked ->
                displayedYear = picked.year
                displayedMonth = picked.monthValue - 1
            }
        }
    }

    Column {
        // Month/Year navigation
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (displayedMonth == 0) {
                        displayedMonth = 11
                        displayedYear--
                    } else {
                        displayedMonth--
                    }
                },
                modifier = Modifier.size(theme.navButtonSize)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Previous month",
                    tint = theme.navIconColor,
                    modifier = Modifier.size(theme.navIconSize)
                )
            }

            // The 1st: on the 31st, "November" from today's date rolls over to December
            val displayCalendar = Calendar.getInstance().apply {
                set(displayedYear, displayedMonth, 1)
            }
            Text(
                text = monthYearFormat.format(displayCalendar.time),
                fontSize = theme.monthYearFontSize,
                fontWeight = FontWeight.Medium,
                color = theme.monthYearColor
            )

            IconButton(
                onClick = {
                    if (displayedMonth == 11) {
                        displayedMonth = 0
                        displayedYear++
                    } else {
                        displayedMonth++
                    }
                },
                modifier = Modifier.size(theme.navButtonSize)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Next month",
                    tint = theme.navIconColor,
                    modifier = Modifier.size(theme.navIconSize)
                )
            }
        }

        Spacer(modifier = Modifier.height(theme.navToWeekdaySpacing))

        // Day of week headers, from the week start setting like the main calendar (Oct 2026)
        val firstDayOfWeek = GlobalAppSettings.current.firstDayOfWeek
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            weekdayInitials(firstDayOfWeek).forEach { day ->
                Text(
                    text = day,
                    fontSize = theme.weekdayFontSize,
                    fontWeight = FontWeight.Medium,
                    color = theme.weekdayColor,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(modifier = Modifier.height(theme.weekdayToGridSpacing))

        // Calendar grid
        val calendarDays = remember(displayedYear, displayedMonth, firstDayOfWeek) {
            generateCalendarDays(displayedYear, displayedMonth, firstDayOfWeek)
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(7),
            modifier = Modifier.height(theme.gridHeight),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            items(calendarDays.size) { index ->
                val dayInfo = calendarDays[index]
                TaskDateCell(
                    dayInfo = dayInfo,
                    currentDate = currentDate,
                    selectedDate = selectedDate,
                    onSelect = onDateSelected
                )
            }
        }
    }
}

/**
 * Data class representing a day in the calendar grid.
 */
internal data class CalendarDayInfo(
    val dayOfMonth: Int,
    val dateString: String,
    val isCurrentMonth: Boolean,
    val isToday: Boolean
)

/** Calendar.DAY_OF_WEEK of the first column for the week start setting. */
private fun AppSettings.FirstDayOfWeek.calendarDay(): Int = when (this) {
    AppSettings.FirstDayOfWeek.Sunday -> Calendar.SUNDAY
    AppSettings.FirstDayOfWeek.Monday -> Calendar.MONDAY
    AppSettings.FirstDayOfWeek.Saturday -> Calendar.SATURDAY
}

/** One-letter weekday headers, starting on the week start setting's day. */
internal fun weekdayInitials(firstDayOfWeek: AppSettings.FirstDayOfWeek): List<String> {
    val sundayFirst = listOf("S", "M", "T", "W", "T", "F", "S")
    val shift = firstDayOfWeek.calendarDay() - Calendar.SUNDAY
    return sundayFirst.drop(shift) + sundayFirst.take(shift)
}

/** Empty cells before [firstOfMonth] in a grid whose first column is [firstDayOfWeek] (also the event date picker). */
internal fun leadingDays(firstOfMonth: LocalDate, firstDayOfWeek: AppSettings.FirstDayOfWeek): Int {
    return (firstOfMonth.dayOfWeek.value - firstDayOfWeek.dayOfWeek.value + 7) % 7
}

/**
 * Generate calendar days for a given month.
 * Returns 42 days (6 weeks) to fill the grid consistently. The first column is [firstDayOfWeek]
 * (Oct 2026: it was always Sunday, whatever the setting).
 */
internal fun generateCalendarDays(
    year: Int,
    month: Int,
    firstDayOfWeek: AppSettings.FirstDayOfWeek = AppSettings.FirstDayOfWeek.Sunday
): List<CalendarDayInfo> {
    val days = mutableListOf<CalendarDayInfo>()
    val calendar = Calendar.getInstance()
    val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    val today = Calendar.getInstance()
    val todayString = dateFormat.format(today.time)

    calendar.set(year, month, 1)
    val monthStartDay = calendar.get(Calendar.DAY_OF_WEEK)
    val daysInMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)

    calendar.add(Calendar.MONTH, -1)
    val daysInPrevMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
    val prevMonthDaysToShow = (monthStartDay - firstDayOfWeek.calendarDay() + 7) % 7

    // Previous month days
    for (i in prevMonthDaysToShow downTo 1) {
        val day = daysInPrevMonth - i + 1
        calendar.set(year, month - 1, day)
        if (month == 0) {
            calendar.set(year - 1, 11, day)
        }
        days.add(CalendarDayInfo(day, dateFormat.format(calendar.time), false, false))
    }

    // Current month days
    for (day in 1..daysInMonth) {
        calendar.set(year, month, day)
        val dateString = dateFormat.format(calendar.time)
        days.add(CalendarDayInfo(day, dateString, true, dateString == todayString))
    }

    // Next month days to fill 42 cells (6 weeks)
    val remainingCells = 42 - days.size
    for (day in 1..remainingCells) {
        calendar.set(year, month + 1, day)
        if (month == 11) {
            calendar.set(year + 1, 0, day)
        }
        days.add(CalendarDayInfo(day, dateFormat.format(calendar.time), false, false))
    }

    return days
}

/**
 * Individual day cell for the task date picker.
 * Touch-optimized with 40dp size and clear visual states.
 */
@Composable
private fun TaskDateCell(
    dayInfo: CalendarDayInfo,
    currentDate: String,
    selectedDate: String?,
    onSelect: (String) -> Unit
) {
    val theme = EInkTheme.TaskDatePickerDialog
    val isCurrentDate = dayInfo.dateString == currentDate
    val isSelected = dayInfo.dateString == selectedDate

    val backgroundColor = when {
        isSelected -> theme.cellSelectedBackground
        isCurrentDate -> theme.cellCurrentDateBackground
        else -> Color.Transparent
    }

    val textColor = when {
        isSelected -> theme.cellSelectedForeground
        !dayInfo.isCurrentMonth -> theme.cellColorOutsideMonth
        isCurrentDate -> theme.cellCurrentDateTextColor
        dayInfo.isToday -> theme.cellTodayTextColor
        else -> theme.cellColor
    }

    Box(
        modifier = Modifier
            .size(theme.cellSize)
            .padding(theme.cellPadding)
            .background(backgroundColor, RoundedCornerShape(theme.cellCornerRadius))
            .then(
                if (isCurrentDate && !isSelected) {
                    Modifier.border(
                        theme.cellCurrentDateBorderWidth,
                        theme.cellCurrentDateBorderColor,
                        RoundedCornerShape(theme.cellCornerRadius)
                    )
                } else Modifier
            )
            .noRippleClickable(enabled = !isCurrentDate && dayInfo.isCurrentMonth) {
                onSelect(dayInfo.dateString)
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = dayInfo.dayOfMonth.toString(),
            fontSize = theme.cellFontSize,
            fontWeight = if (dayInfo.isToday) FontWeight.Bold else FontWeight.Normal,
            color = textColor,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Wrapper composable that provides the full dialog popup container.
 * Used by MoveTaskDialog (individual task) and TaskOperationDialog (bulk actions).
 *
 * @param title Dialog title (e.g., "Task Management", "Copy Tasks")
 * @param currentDate The task's current date
 * @param actionButtonLabel Text for the primary action button (e.g., "Move", "Copy")
 * @param onDateSelected Callback when user confirms with selected date
 * @param onDelete Optional delete callback - shows Delete button if provided
 * @param onEdit Optional edit callback - shows Edit button if provided
 * @param onCopy Optional copy callback - shows Copy button if provided. Receives selected date.
 * @param onDismiss Callback to dismiss the dialog
 */
@Composable
fun TaskDatePickerDialog(
    title: String,
    currentDate: String,
    actionButtonLabel: String,
    onDateSelected: (String) -> Unit,
    onDelete: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onCopy: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val theme = EInkTheme.TaskDatePickerDialog
    val today = remember { LocalDate.now() }
    val todayStr = remember(today) { today.toString() }
    val rawNextDayStr = remember(currentDate) {
        runCatching { LocalDate.parse(currentDate).plusDays(1).toString() }.getOrDefault(today.plusDays(1).toString())
    }
    val secondQuickDateStr = if (rawNextDayStr == todayStr) today.plusDays(1).toString() else rawNextDayStr
    val secondQuickLabel = if (currentDate == todayStr || rawNextDayStr == todayStr) "Tomorrow" else "Next Day"
    var selectedDate by remember(currentDate) {
        mutableStateOf<String?>(if (currentDate != todayStr) todayStr else secondQuickDateStr)
    }

    Popup(
        alignment = Alignment.Center,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true, dismissOnBackPress = true)
    ) {
        // Scrim: tapping outside the dialog dismisses it (matches TaskDueDateDialog exactly)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .noRippleClickable { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(theme.dialogWidth)
                    .background(theme.dialogBackground, RoundedCornerShape(theme.dialogCornerRadius))
                    .border(theme.dialogBorderWidth, theme.dialogBorderColor, RoundedCornerShape(theme.dialogCornerRadius))
                    .noRippleClickable { /* consume click, don't dismiss */ }
            ) {
                Column(
                    modifier = Modifier.padding(theme.dialogPadding)
                ) {
                // Title
                Text(
                    text = title,
                    fontSize = theme.titleFontSize,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    color = theme.titleColor
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val todayEnabled = currentDate != todayStr
                    QuickDateChoiceButton(
                        label = "Today",
                        selected = selectedDate == todayStr && todayEnabled,
                        enabled = todayEnabled,
                        onClick = { selectedDate = todayStr },
                        modifier = Modifier.weight(1f)
                    )
                    QuickDateChoiceButton(
                        label = secondQuickLabel,
                        selected = selectedDate == secondQuickDateStr,
                        enabled = true,
                        onClick = { selectedDate = secondQuickDateStr },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Date picker content
                TaskDatePickerContent(
                    currentDate = currentDate,
                    selectedDate = selectedDate,
                    onDateSelected = { selectedDate = it }
                )

                Spacer(modifier = Modifier.height(theme.gridToButtonsSpacing))

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (onDelete != null || onEdit != null) Arrangement.SpaceBetween else Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left-side buttons (Delete + Edit)
                    Row {
                        // Delete button
                        if (onDelete != null) {
                            Box(
                                modifier = Modifier
                                    .height(EInkTheme.Button.height)
                                    .background(theme.deleteButtonBackground, RoundedCornerShape(theme.buttonCornerRadius))
                                    .noRippleClickable { onDelete() }
                                    .padding(horizontal = theme.buttonHorizontalPadding),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "Delete",
                                    color = theme.deleteButtonTextColor,
                                    fontSize = EInkTheme.Typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        // Edit button
                        if (onEdit != null) {
                            if (onDelete != null) {
                                Spacer(modifier = Modifier.width(theme.buttonRowSpacing))
                            }
                            Box(
                                modifier = Modifier
                                    .height(EInkTheme.Button.height)
                                    .background(EInkTheme.Button.background, RoundedCornerShape(theme.buttonCornerRadius))
                                    .border(EInkTheme.Divider.thickness, EInkTheme.Button.borderColor, RoundedCornerShape(theme.buttonCornerRadius))
                                    .noRippleClickable { onEdit() }
                                    .padding(horizontal = theme.buttonHorizontalPadding),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "Edit",
                                    color = EInkTheme.Button.textColor,
                                    fontSize = EInkTheme.Typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    // Right-side buttons (Cancel + [Copy] + Action)
                    Row {
                        // Cancel button
                        Box(
                            modifier = Modifier
                                .height(EInkTheme.Button.height)
                                .background(EInkTheme.Button.background, RoundedCornerShape(theme.buttonCornerRadius))
                                .border(EInkTheme.Divider.thickness, EInkTheme.Button.borderColor, RoundedCornerShape(theme.buttonCornerRadius))
                                .noRippleClickable { onDismiss() }
                                .padding(horizontal = theme.buttonHorizontalPadding),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Cancel",
                                color = EInkTheme.Button.textColor,
                                fontSize = EInkTheme.Typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        // Copy button (optional, outlined style between Cancel and primary action)
                        val canAct = selectedDate != null && selectedDate != currentDate
                        if (onCopy != null) {
                            Spacer(modifier = Modifier.width(theme.buttonRowSpacing))

                            Box(
                                modifier = Modifier
                                    .height(EInkTheme.Button.height)
                                    .background(
                                        if (canAct) EInkTheme.Button.background else EInkTheme.Colors.lightGray,
                                        RoundedCornerShape(theme.buttonCornerRadius)
                                    )
                                    .border(EInkTheme.Divider.thickness, EInkTheme.Button.borderColor, RoundedCornerShape(theme.buttonCornerRadius))
                                    .noRippleClickable(enabled = canAct) {
                                        selectedDate?.let { onCopy(it) }
                                    }
                                    .padding(horizontal = theme.buttonHorizontalPadding),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "Copy",
                                    color = if (canAct) EInkTheme.Button.textColor else EInkTheme.Colors.darkGray,
                                    fontSize = EInkTheme.Typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(theme.buttonRowSpacing))

                        // Primary action button (Move/Copy)
                        Box(
                            modifier = Modifier
                                .height(EInkTheme.Button.height)
                                .background(
                                    if (canAct) EInkTheme.Button.primaryBackground else EInkTheme.Colors.lightGray,
                                    RoundedCornerShape(theme.buttonCornerRadius)
                                )
                                .noRippleClickable(enabled = canAct) {
                                    selectedDate?.let { onDateSelected(it) }
                                }
                                .padding(horizontal = theme.buttonHorizontalPadding),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                actionButtonLabel,
                                color = if (canAct) EInkTheme.Button.primaryTextColor else EInkTheme.Colors.darkGray,
                                fontSize = EInkTheme.Typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

/**
 * Dialog for moving or copying a memo page to Today, the next day, or any chosen calendar date.
 */
@Composable
fun MoveMemoPageDialog(
    currentDate: String,
    onMoveToDate: (String) -> Unit,
    onCopyToDate: (String) -> Unit,
    onDismiss: () -> Unit,
    initialCopyMode: Boolean = false,
    copyOnly: Boolean = false
) {
    val theme = EInkTheme.TaskDatePickerDialog
    val today = remember { LocalDate.now() }
    val todayStr = remember(today) { today.toString() }
    val rawNextDayStr = remember(currentDate) {
        runCatching { LocalDate.parse(currentDate).plusDays(1).toString() }.getOrDefault(today.plusDays(1).toString())
    }
    val secondQuickDateStr = if (rawNextDayStr == todayStr) today.plusDays(1).toString() else rawNextDayStr
    val secondQuickLabel = if (currentDate == todayStr || rawNextDayStr == todayStr) "Tomorrow" else "Next Day"
    var selectedDate by remember(currentDate) {
        mutableStateOf<String?>(if (currentDate != todayStr) todayStr else secondQuickDateStr)
    }

    Popup(
        alignment = Alignment.Center,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true, dismissOnBackPress = true)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .noRippleClickable { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(theme.dialogWidth)
                    .background(theme.dialogBackground, RoundedCornerShape(theme.dialogCornerRadius))
                    .border(theme.dialogBorderWidth, theme.dialogBorderColor, RoundedCornerShape(theme.dialogCornerRadius))
                    .noRippleClickable { }
            ) {
                Column(
                    modifier = Modifier.padding(theme.dialogPadding)
                ) {
                    Text(
                        text = when {
                            copyOnly -> "Copy Notes to Date"
                            initialCopyMode -> "Copy Page"
                            else -> "Move Page"
                        },
                        fontSize = theme.titleFontSize,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        color = theme.titleColor
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val todayEnabled = currentDate != todayStr
                        val todaySelected = selectedDate == todayStr && todayEnabled
                        QuickDateChoiceButton(
                            label = "Today",
                            selected = todaySelected,
                            enabled = todayEnabled,
                            onClick = { selectedDate = todayStr },
                            modifier = Modifier.weight(1f)
                        )
                        val nextSelected = selectedDate == secondQuickDateStr
                        QuickDateChoiceButton(
                            label = secondQuickLabel,
                            selected = nextSelected,
                            enabled = true,
                            onClick = { selectedDate = secondQuickDateStr },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    TaskDatePickerContent(
                        currentDate = currentDate,
                        selectedDate = selectedDate,
                        onDateSelected = { selectedDate = it }
                    )

                    Spacer(modifier = Modifier.height(theme.gridToButtonsSpacing))

                    val canAct = selectedDate != null && selectedDate != currentDate
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .height(EInkTheme.Button.height)
                                .background(EInkTheme.Button.background, RoundedCornerShape(theme.buttonCornerRadius))
                                .border(EInkTheme.Divider.thickness, EInkTheme.Button.borderColor, RoundedCornerShape(theme.buttonCornerRadius))
                                .noRippleClickable { onDismiss() }
                                .padding(horizontal = theme.buttonHorizontalPadding),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Cancel",
                                color = EInkTheme.Button.textColor,
                                fontSize = EInkTheme.Typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        Spacer(modifier = Modifier.width(theme.buttonRowSpacing))

                        val copyPrimary = initialCopyMode || copyOnly
                        if (!copyOnly) {
                            Box(
                                modifier = Modifier
                                    .height(EInkTheme.Button.height)
                                    .background(
                                        if (!canAct) EInkTheme.Colors.lightGray
                                        else if (!copyPrimary) EInkTheme.Button.background
                                        else EInkTheme.Button.background,
                                        RoundedCornerShape(theme.buttonCornerRadius)
                                    )
                                    .border(EInkTheme.Divider.thickness, EInkTheme.Button.borderColor, RoundedCornerShape(theme.buttonCornerRadius))
                                    .noRippleClickable(enabled = canAct) {
                                        selectedDate?.let { if (copyPrimary) onMoveToDate(it) else onCopyToDate(it) }
                                    }
                                    .padding(horizontal = theme.buttonHorizontalPadding),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (copyPrimary) "Move" else "Copy",
                                    color = if (canAct) EInkTheme.Button.textColor else EInkTheme.Colors.darkGray,
                                    fontSize = EInkTheme.Typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            Spacer(modifier = Modifier.width(theme.buttonRowSpacing))
                        }

                        Box(
                            modifier = Modifier
                                .height(EInkTheme.Button.height)
                                .background(
                                    if (canAct) EInkTheme.Button.primaryBackground else EInkTheme.Colors.lightGray,
                                    RoundedCornerShape(theme.buttonCornerRadius)
                                )
                                .noRippleClickable(enabled = canAct) {
                                    selectedDate?.let { if (copyPrimary) onCopyToDate(it) else onMoveToDate(it) }
                                }
                                .padding(horizontal = theme.buttonHorizontalPadding),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (copyPrimary) "Copy" else "Move",
                                color = if (canAct) EInkTheme.Button.primaryTextColor else EInkTheme.Colors.darkGray,
                                fontSize = EInkTheme.Typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun QuickDateChoiceButton(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(EInkTheme.TaskDatePickerDialog.buttonCornerRadius)
    val bg = when {
        !enabled -> EInkTheme.Colors.lightGray
        selected -> EInkTheme.Selection.background
        else -> EInkTheme.Colors.background
    }
    val fg = when {
        !enabled -> EInkTheme.Colors.darkGray
        selected -> EInkTheme.Selection.foreground
        else -> EInkTheme.Colors.primary
    }
    Box(
        modifier = modifier
            .height(38.dp)
            .background(bg, shape)
            .border(EInkTheme.Divider.thickness, EInkTheme.Colors.primary, shape)
            .noRippleClickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = EInkTheme.Typography.bodyMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}
