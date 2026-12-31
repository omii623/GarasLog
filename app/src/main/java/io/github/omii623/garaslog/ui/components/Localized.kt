package io.github.omii623.garaslog.ui.components

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.domain.model.Currency
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAccessor
import java.util.Locale

/*
 * Nyelvfüggő megjelenítés. Mindig az app aktuális nyelvét használja (LocalConfiguration),
 * nem a Locale.getDefault()-ot, ami az alkalmazásonkénti nyelvváltás után is a telefon nyelve maradhat.
 */

/** Az app aktuális nyelve. */
@Composable
fun appLocale(): Locale = LocalConfiguration.current.locales[0]

/**
 * Dátum / idő formázása. A minta a strings.xml-ből jön ([R.string.fmt_month_year] stb.),
 * mert a sorrend nyelvenként más („2026. november” vs. „November 2026”).
 */
@Composable
fun formatDate(value: TemporalAccessor, @StringRes pattern: Int): String =
    DateTimeFormatter.ofPattern(stringResource(pattern), appLocale()).format(value)

/**
 * Pénznem neve az app nyelvén (pl. „magyar forint” → „Hungarian Forint”).
 * ISO kódnál a rendszer fordítását használja, különben a tárolt nevet.
 */
@Composable
fun currencyDisplayName(currency: Currency): String = currencyName(currency, appLocale())

/** Mint a [currencyDisplayName], Compose nélkül (a widgetekhez). */
fun currencyName(currency: Currency, locale: Locale): String =
    runCatching { java.util.Currency.getInstance(currency.code).getDisplayName(locale) }
        .getOrNull()
        ?.takeIf { it.isNotBlank() && it != currency.code }
        ?.replaceFirstChar { it.titlecase(locale) }
        ?: currency.name

/** Lenyíló listákhoz: „HUF – Magyar forint”. */
@Composable
fun currencyLabel(currency: Currency): String = "${currency.code} – ${currencyDisplayName(currency)}"
