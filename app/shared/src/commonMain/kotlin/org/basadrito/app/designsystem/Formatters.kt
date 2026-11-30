package org.basadrito.app.designsystem

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Formato de notas y cantidades académicas compartido por las pantallas. coma española ("13,5")
 * salvo [decimalDot] y [signedDecimal], que usan punto.
 */

/** Nota con coma y decimales recortados: 13 → "13"; 14,7 → "14,7". */
fun decimalText(value: Double, decimals: Int = 2): String {
    val factor =
        when {
            decimals <= 0 -> 1
            decimals == 1 -> 10
            else -> 100
        }
    val scaled = (value * factor).roundToInt()
    val whole = scaled / factor
    val rest = abs(scaled % factor)
    if (rest == 0) return whole.toString()
    val digits = rest.toString().padStart(decimals.coerceAtLeast(1), '0').trimEnd('0')
    return "$whole,$digits"
}

/** Créditos sin decimales cuando son enteros; el diseño muestra "144 / 220". */
fun wholeText(value: Double): String =
    when {
        value % 1.0 == 0.0 -> value.toLong().toString()
        else -> decimalText(value, 1).trimEnd('0').trimEnd(',')
    }

/** Nota con punto decimal para gráficos y descripciones: 14,7 → "14.7". */
fun decimalDot(value: Double, decimals: Int): String =
    decimalText(value, decimals).replace(',', '.')

/** Diferencia con signo: +0.5 / −1.2. */
fun signedDecimal(value: Double, decimals: Int): String {
    val text = decimalDot(abs(value), decimals)
    return if (value >= 0) "+$text" else "−$text"
}

/** Nota con decimales fijos y coma española: 8.0 → "8,0"; 14.7 → "14,70". */
fun fixedText(value: Double, decimals: Int): String {
    val factor =
        when {
            decimals <= 0 -> 1
            decimals == 1 -> 10
            decimals == 2 -> 100
            else -> 1000
        }
    val scaled = (value * factor).roundToInt()
    val whole = scaled / factor
    val rest = abs(scaled % factor)
    return if (decimals <= 0) whole.toString()
    else "$whole,${rest.toString().padStart(decimals, '0')}"
}

/** Quita los ceros finales para notas enteras: 13.0 → "13". */
fun compactText(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else decimalText(value, 1)

/** "1 pendiente" / "3 pendientes"; sirve para faltas y avisos. */
fun countLabel(count: Int, singular: String, plural: String) =
    if (count == 1) "1 $singular" else "$count $plural"
