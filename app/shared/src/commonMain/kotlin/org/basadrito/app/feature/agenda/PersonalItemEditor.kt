package org.basadrito.app.feature.agenda

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import org.basadrito.app.designsystem.*
import org.basadrito.app.domain.calendar.*

@Composable
fun PersonalItemEditor(
    item: PersonalItem,
    onDismiss: () -> Unit,
    onSave: suspend (PersonalItem) -> Result<Unit>,
    onDelete: suspend (String) -> Result<Unit>,
) {
    val palette = LocalGlassPalette.current
    val isNew = item.id.isBlank()
    var title by rememberSaveable(item.id) { mutableStateOf(item.title) }
    var description by rememberSaveable(item.id) { mutableStateOf(item.description) }
    var date by rememberSaveable(item.id) { mutableStateOf(item.date.orEmpty()) }
    var time by rememberSaveable(item.id) { mutableStateOf(item.time.orEmpty()) }
    var type by rememberSaveable(item.id) { mutableStateOf(item.kind.editorLabel()) }
    // El recordatorio es solo local: PersonalItem no tiene campo para persistirlo.
    var reminder by rememberSaveable(item.id) { mutableStateOf(false) }
    var reminderLead by rememberSaveable(item.id) { mutableStateOf("2 h antes") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val save: () -> Unit = {
        if (!busy) {
            val edited =
                item.copy(
                    title = title.trim(),
                    description = description.trim(),
                    kind = kindFor(type),
                    date = date.trim().ifBlank { null },
                    time = time.trim().ifBlank { null },
                )
            val problem = runCatching { edited.validate() }.exceptionOrNull()
            if (problem != null) {
                error = problem.message ?: "Revisa los datos del evento."
            } else {
                error = null
                busy = true
                scope.launch {
                    onSave(edited)
                        .fold(
                            onSuccess = { onDismiss() },
                            onFailure = { error = "No se pudo guardar. Intenta nuevamente." },
                        )
                    busy = false
                }
            }
        }
    }
    val remove: () -> Unit = {
        if (!busy) {
            error = null
            busy = true
            scope.launch {
                onDelete(item.id)
                    .fold(
                        onSuccess = { onDismiss() },
                        onFailure = { error = "No se pudo eliminar. Intenta nuevamente." },
                    )
                busy = false
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            Modifier.fillMaxSize().padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            val wide = maxWidth >= 560.dp
            val compact = maxWidth < 470.dp
            Surface(
                Modifier.widthIn(max = 620.dp).fillMaxWidth().heightIn(max = 630.dp),
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, palette.cardBorder),
                shadowElevation = 12.dp,
            ) {
                Column(Modifier.fillMaxWidth().fillMaxHeight()) {
                    EditorHeader(isNew, busy, palette, onDismiss)
                    DesktopDivider()
                    if (wide) {
                        Row(
                            Modifier.weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            Column(
                                Modifier.weight(1f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                EditorFields(
                                    type = type,
                                    onType = { type = it },
                                    title = title,
                                    onTitle = { title = it },
                                    description = description,
                                    onDescription = { description = it },
                                    date = date,
                                    onDate = { date = it },
                                    time = time,
                                    onTime = { time = it },
                                    reminder = reminder,
                                    onReminder = { reminder = it },
                                    reminderLead = reminderLead,
                                    onReminderLead = { reminderLead = it },
                                    enabled = !busy,
                                    error = error,
                                )
                            }
                            EditorPreview(
                                title = title,
                                description = description,
                                date = date,
                                time = time,
                                type = type,
                                modifier =
                                    Modifier.width(216.dp)
                                        .fillMaxHeight()
                                        .verticalScroll(rememberScrollState()),
                            )
                        }
                    } else {
                        Column(
                            Modifier.weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            EditorFields(
                                type = type,
                                onType = { type = it },
                                title = title,
                                onTitle = { title = it },
                                description = description,
                                onDescription = { description = it },
                                date = date,
                                onDate = { date = it },
                                time = time,
                                onTime = { time = it },
                                reminder = reminder,
                                onReminder = { reminder = it },
                                reminderLead = reminderLead,
                                onReminderLead = { reminderLead = it },
                                enabled = !busy,
                                error = error,
                            )
                            EditorPreview(
                                title = title,
                                description = description,
                                date = date,
                                time = time,
                                type = type,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    DesktopDivider()
                    if (confirmDelete) {
                        DeleteConfirmation(
                            busy,
                            palette,
                            onCancel = { confirmDelete = false },
                            onDelete = remove,
                        )
                    } else if (compact) {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)
                        ) {
                            if (!isNew) {
                                TextButton(
                                    enabled = !busy,
                                    onClick = { confirmDelete = true },
                                    modifier = Modifier.align(Alignment.Start),
                                ) {
                                    Text("Eliminar", color = palette.warning, fontSize = 12.sp)
                                }
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                EditorSecondaryButton("Cancelar", !busy, onDismiss)
                                Spacer(Modifier.width(8.dp))
                                EditorPrimaryButton(
                                    if (isNew) "Guardar evento" else "Guardar cambios",
                                    busy,
                                    !busy,
                                    save,
                                )
                            }
                        }
                    } else {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!isNew) {
                                TextButton(enabled = !busy, onClick = { confirmDelete = true }) {
                                    Text("Eliminar", color = palette.warning, fontSize = 12.sp)
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            EditorSecondaryButton("Cancelar", !busy, onDismiss)
                            Spacer(Modifier.width(8.dp))
                            EditorPrimaryButton(
                                if (isNew) "Guardar evento" else "Guardar cambios",
                                busy,
                                !busy,
                                save,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorHeader(
    isNew: Boolean,
    busy: Boolean,
    palette: GlassPalette,
    onDismiss: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 20.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(palette.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            DeskIcon(DeskIconKind.CALENDAR, Modifier.size(22.dp), palette.accent)
        }
        Column(Modifier.weight(1f)) {
            Text(
                if (isNew) "Agregar evento" else "Editar evento",
                color = palette.strong,
                fontSize = 20.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                DeskIcon(DeskIconKind.LOCK, Modifier.size(11.dp), palette.faint)
                Text(
                    "Solo tú verás este evento",
                    color = palette.faint,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                )
            }
        }
        DesktopIconCircle(
            "Cerrar editor",
            onDismiss,
            size = 34.dp,
            background = palette.card,
            enabled = !busy,
        ) {
            DeskIcon(DeskIconKind.CLOSE, Modifier.size(16.dp), palette.muted)
        }
    }
}

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
private fun ColumnScope.EditorFields(
    type: String,
    onType: (String) -> Unit,
    title: String,
    onTitle: (String) -> Unit,
    description: String,
    onDescription: (String) -> Unit,
    date: String,
    onDate: (String) -> Unit,
    time: String,
    onTime: (String) -> Unit,
    reminder: Boolean,
    onReminder: (Boolean) -> Unit,
    reminderLead: String,
    onReminderLead: (String) -> Unit,
    enabled: Boolean,
    error: String?,
) {
    val palette = LocalGlassPalette.current
    EditorLabel("Tipo")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        editorTypes.forEach { option ->
            val isSelected = type == option
            Box(
                Modifier.weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) palette.strong else palette.card)
                    .border(
                        BorderStroke(
                            1.dp,
                            if (isSelected) Color.Transparent else palette.cardBorder,
                        ),
                        RoundedCornerShape(10.dp),
                    )
                    .clickable(enabled = enabled, role = Role.Button) { onType(option) }
                    .semantics {
                        selected = isSelected
                        contentDescription = "Tipo $option"
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    option,
                    color = if (isSelected) palette.base else palette.muted,
                    fontSize = 9.5.sp,
                    lineHeight = 12.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    EditorField(
        "Título · obligatorio",
        title,
        onTitle,
        "Ej. Informe de laboratorio 3",
        enabled,
        leading = DeskIconKind.FILE_TEXT,
    )
    EditorField(
        "Descripción · opcional",
        description,
        onDescription,
        "Agrega una nota breve",
        enabled,
        singleLine = false,
        minHeight = 72.dp,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        EditorField(
            "Fecha · AAAA-MM-DD",
            date,
            onDate,
            "2026-11-26",
            enabled,
            trailing = DeskIconKind.CALENDAR,
            trailingDescription = "La fecha se escribe como AAAA-MM-DD",
            modifier = Modifier.weight(1.5f),
        )
        EditorField(
            "Hora · HH:mm",
            time,
            onTime,
            "10:00",
            enabled,
            leading = DeskIconKind.CLOCK,
            modifier = Modifier.weight(1f),
        )
    }
    var choosingTime by remember { mutableStateOf(false) }
    TextButton(enabled = enabled, onClick = { choosingTime = true }) {
        Text(if (time.isBlank()) "Elegir hora" else "Cambiar hora")
    }
    if (choosingTime) {
        val clock = androidx.compose.material3.rememberTimePickerState(
            initialHour = time.substringBefore(':').toIntOrNull()?.takeIf { it in 0..23 } ?: 9,
            initialMinute = time.substringAfter(':', "").toIntOrNull()?.takeIf { it in 0..59 } ?: 0,
            is24Hour = true,
        )
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { choosingTime = false },
            title = { Text("Elegir hora") },
            text = { androidx.compose.material3.TimeInput(clock) },
            confirmButton = {
                TextButton({
                    onTime(clock.hour.toString().padStart(2, '0') + ":" + clock.minute.toString().padStart(2, '0'))
                    if (date.isBlank()) onDate(institutionToday())
                    choosingTime = false
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton({ choosingTime = false }) { Text("Cancelar") } },
        )
    }
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card)
            .border(BorderStroke(1.dp, palette.cardBorder), RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Avisarme antes",
                    color = palette.strong,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    if (reminder) "Elige cuándo quieres el aviso"
                    else "Sin recordatorio automático",
                    color = palette.faint,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                )
            }
            GlassSwitch(
                checked = reminder,
                enabled = enabled,
                color = previewTone(type),
                onChange = onReminder,
                description = "Avisarme antes de este evento",
            )
        }
        if (reminder) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                reminderOptions.forEach { option ->
                    val isSelected = reminderLead == option
                    Box(
                        Modifier.weight(1f)
                            .height(28.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (isSelected) palette.strong else palette.card)
                            .border(
                                BorderStroke(
                                    1.dp,
                                    if (isSelected) Color.Transparent else palette.cardBorder,
                                ),
                                RoundedCornerShape(50),
                            )
                            .clickable(enabled = enabled, role = Role.Button) {
                                onReminderLead(option)
                            }
                            .semantics {
                                selected = isSelected
                                contentDescription = "Avisar $option"
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            option,
                            color = if (isSelected) palette.base else palette.muted,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "El recordatorio del sistema se configurará cuando la agenda lo soporte.",
                color = palette.faint,
                fontSize = 10.sp,
                lineHeight = 14.sp,
            )
        }
    }
    if (error != null) {
        Box(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.warningSoft)
                .padding(10.dp)
        ) {
            Text(error, color = palette.warning, fontSize = 11.sp, lineHeight = 15.sp)
        }
    }
    Spacer(Modifier.height(2.dp))
}

@Composable
private fun EditorLabel(text: String) {
    Text(
        text,
        color = LocalGlassPalette.current.muted,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
private fun EditorField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minHeight: Dp = 42.dp,
    leading: DeskIconKind? = null,
    trailing: DeskIconKind? = null,
    trailingDescription: String? = null,
) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(11.dp)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        EditorLabel(label)
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = minHeight)
                .clip(shape)
                .background(palette.card)
                .border(BorderStroke(1.dp, palette.cardBorder), shape)
                .padding(horizontal = 10.dp, vertical = if (singleLine) 0.dp else 9.dp),
            verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (leading != null) DeskIcon(leading, Modifier.size(16.dp), palette.faint)
            Box(
                Modifier.weight(1f)
                    .then(if (singleLine) Modifier else Modifier.heightIn(min = 50.dp))
                    .semantics { contentDescription = label }
            ) {
                if (value.isEmpty()) {
                    Text(
                        placeholder,
                        color = palette.faint,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        maxLines = if (singleLine) 1 else 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    enabled = enabled,
                    singleLine = singleLine,
                    textStyle =
                        TextStyle(color = palette.strong, fontSize = 12.sp, lineHeight = 17.sp),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (trailing != null) {
                Box(
                    Modifier.size(28.dp)
                        .clip(CircleShape)
                        .background(palette.cardBorder.copy(alpha = .55f))
                        .semantics { trailingDescription?.let { contentDescription = it } },
                    contentAlignment = Alignment.Center,
                ) {
                    DeskIcon(trailing, Modifier.size(14.dp), palette.muted)
                }
            }
        }
    }
}

@Composable
private fun EditorPreview(
    title: String,
    description: String,
    date: String,
    time: String,
    type: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    val tone = previewTone(type)
    val visibleTitle = title.trim().ifBlank { "Sin título" }
    val visibleDescription = description.trim().ifBlank { "Sin descripción" }
    val dateValid = validCivilDate(date)
    val dayNumber = if (dateValid) date.takeLast(2).toInt().toString() else "—"
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Vista previa",
            color = palette.strong,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            "Así se verá en tu calendario",
            color = palette.faint,
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
        )
        Surface(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = palette.card,
            border = BorderStroke(1.dp, palette.cardBorder),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        dayNumber,
                        color = palette.strong,
                        fontSize = 24.sp,
                        lineHeight = 27.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text(
                            previewMonth(date),
                            color = palette.faint,
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                        )
                        Text(
                            previewWeekday(date),
                            color = palette.faint,
                            fontSize = 9.sp,
                            lineHeight = 12.sp,
                        )
                    }
                }
                Box(
                    Modifier.fillMaxWidth()
                        .height(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(tone.copy(alpha = .16f))
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        visibleTitle,
                        color = tone,
                        fontSize = 9.5.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(palette.cardBorder))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier.size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(tone.copy(alpha = .16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        DeskIcon(previewIcon(type), Modifier.size(16.dp), tone)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            visibleTitle,
                            color = palette.strong,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            previewWhen(date, time),
                            color = palette.faint,
                            fontSize = 9.5.sp,
                            lineHeight = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DeskIcon(DeskIconKind.FILE_TEXT, Modifier.size(13.dp), palette.faint)
                    Text(
                        visibleDescription,
                        color = palette.faint,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(tone.copy(alpha = .14f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        type,
                        color = tone,
                        fontSize = 9.5.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DeskIcon(DeskIconKind.LOCK, Modifier.size(11.dp), palette.faint)
                    Text(
                        "Solo tú verás este evento",
                        color = palette.faint,
                        fontSize = 9.5.sp,
                        lineHeight = 12.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun DeleteConfirmation(
    busy: Boolean,
    palette: GlassPalette,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "¿Eliminar este evento?",
                color = palette.strong,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "Esta acción no se puede deshacer.",
                color = palette.faint,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
            )
        }
        EditorSecondaryButton("Cancelar", !busy, onCancel)
        EditorDangerButton(if (busy) "Eliminando…" else "Eliminar", !busy, onDelete)
    }
}

@Composable
private fun EditorSecondaryButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val palette = LocalGlassPalette.current
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.height(42.dp)
            .clip(shape)
            .background(palette.card)
            .border(BorderStroke(1.dp, palette.cardBorder), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = palette.muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun EditorDangerButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val palette = LocalGlassPalette.current
    Row(
        Modifier.height(42.dp)
            .clip(RoundedCornerShape(50))
            .background(palette.warningSoft)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = palette.warning,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun EditorPrimaryButton(
    label: String,
    busy: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    Row(
        Modifier.height(42.dp)
            .clip(RoundedCornerShape(50))
            .background(palette.strong)
            .alpha(if (enabled || busy) 1f else .6f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        if (busy) {
            CircularProgressIndicator(
                Modifier.size(14.dp),
                color = palette.base,
                strokeWidth = 2.dp,
            )
        } else {
            DeskIcon(DeskIconKind.CHECK_CIRCLE, Modifier.size(15.dp), palette.base)
        }
        Text(
            if (busy) "Guardando…" else label,
            color = palette.base,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

private val editorTypes = listOf("Examen", "Trabajo", "Recordatorio", "Otro")
private val reminderOptions = listOf("1 día antes", "2 h antes", "30 min antes")

private fun PersonalKind.editorLabel(): String =
    when (this) {
        PersonalKind.EXAM -> "Examen"
        PersonalKind.TASK -> "Trabajo"
        PersonalKind.EVENT -> "Recordatorio"
    }

private fun kindFor(type: String): PersonalKind =
    when (type) {
        "Examen" -> PersonalKind.EXAM
        "Trabajo" -> PersonalKind.TASK
        else -> PersonalKind.EVENT
    }

private fun previewTone(type: String): Color =
    when (type) {
        "Examen" -> Color(0xFF9C5A0E)
        "Trabajo" -> Color(0xFFC63F5C)
        "Recordatorio" -> Color(0xFF6656D9)
        else -> Color(0xFF3E72C9)
    }

private fun previewIcon(type: String): DeskIconKind =
    when (type) {
        "Examen" -> DeskIconKind.TARGET
        "Trabajo" -> DeskIconKind.FILE_TEXT
        "Recordatorio" -> DeskIconKind.BELL
        else -> DeskIconKind.CALENDAR
    }

private val previewMonths =
    listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
private val previewWeekdays = listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")

private fun previewMonth(date: String): String =
    if (!validCivilDate(date)) "sin fecha"
    else previewMonths[CalendarMonth.containing(date).month - 1]

private fun previewWeekday(date: String): String =
    if (!validCivilDate(date)) ""
    else {
        val month = CalendarMonth.containing(date)
        previewWeekdays[(month.mondayOffset + date.takeLast(2).toInt() - 1) % 7]
    }

private fun previewWhen(date: String, time: String): String {
    val day =
        if (!validCivilDate(date)) "Fecha por definir"
        else "${previewWeekday(date)} ${date.takeLast(2).toInt()} ${previewMonth(date)}"
    return if (time.isBlank()) day else "$day · ${time.trim()}"
}
