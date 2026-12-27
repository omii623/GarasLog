package io.github.omii623.garaslog.ui.transaction

import io.github.omii623.garaslog.domain.model.Currency
import io.github.omii623.garaslog.domain.money.AmountParser
import io.github.omii623.garaslog.domain.money.CurrencyConverter
import io.github.omii623.garaslog.domain.money.ExchangeMath
import io.github.omii623.garaslog.domain.money.MoneyFormatter

/**
 * Kézzel beírt vagy a szerkesztett tételből betöltött árfolyam: a szöveg és az iránya együtt.
 *
 * Az irányt nem szabad a mai árfolyamból kitalálni: közel 1:1 párnál (EUR/CHF, EUR/USD) a rögzítés óta átfordulhatott,
 * és a „1,087” hirtelen az ellenkezőjét jelentené.
 *
 * @param inverted a szöveg a cél pénznem egységére vonatkozik („1 cél = X forrás”)
 */
data class RateInput(val text: String, val inverted: Boolean) {
    companion object {
        /** A rögzített belső árfolyam (1 forrás = [rate] cél) szerkeszthető alakja: 1 drágább = X olcsóbb. */
        fun ofStored(rate: Double): RateInput {
            val inverted = rate < 1
            return RateInput(AmountParser.rateToEditText(ExchangeMath.toDisplay(rate, inverted)), inverted)
        }
    }
}

/**
 * Egy átváltás az űrlapon.
 * @param rate 1 forrás egység = ? cél egység; null, ha a beírt érték érvénytelen vagy hiányzik
 * @param amountMinor az átváltott összeg; null, ha nem számolható
 */
data class ConvertedAmount(val field: RateField, val rate: Double?, val amountMinor: Long?)

/** A szerkesztett tétel rögzített átváltása: [fromMinor] [fromCode] = [toMinor] [toCode], az űrlapon [input] árfolyammal. */
data class RecordedConversion(
    val fromMinor: Long,
    val fromCode: String,
    val toCode: String,
    val input: RateInput?,
    val rate: Double?,
    val toMinor: Long,
)

/**
 * Egy árfolyammező bemenete.
 * @param input a beírt vagy betöltött árfolyam; null: a tárolt (mai) árfolyam az alapérték
 * @param recorded szerkesztésnél a tétel rögzített átváltása. Amíg a pénznemek és az árfolyam nem változnak, a pontos
 *   árfolyama – amíg az összeg sem, az eredménye is – marad: a mező kerekített (4 tizedes), abból újraszámolva az
 *   összeg elcsúszna.
 */
data class RateFieldInput(val input: RateInput?, val recorded: RecordedConversion?, val showErrors: Boolean)

/**
 * Átváltás [from] → [to] irányban, árfolyammezővel (bevétel, kiadás, kölcsön mozgása): a mező „1 drágább = X olcsóbb”
 * formában mutatja az árfolyamot.
 */
fun convertWithField(from: Currency, to: Currency, amountMinor: Long?, converter: CurrencyConverter, field: RateFieldInput): ConvertedAmount {
    val stored = converter.rate(from.code, to.code)
    // Tárolt árfolyam híján a tizedesek döntenek.
    val inverted = field.input?.inverted ?: ExchangeMath.isDisplayInverted(stored, from.decimals, to.decimals)
    val text = field.input?.text ?: stored?.let { AmountParser.rateToEditText(ExchangeMath.toDisplay(it, inverted)) }.orEmpty()

    val unchanged = field.recorded?.takeIf { it.fromCode == from.code && it.toCode == to.code && it.input == field.input }
    val rate = unchanged?.rate ?: AmountParser.parseRate(text)?.let { ExchangeMath.fromDisplay(it, inverted) }
    val converted = unchanged?.takeIf { it.fromMinor == amountMinor }?.toMinor ?: convert(amountMinor, from, to, rate)
    val rateField = RateField(
        leftCode = if (inverted) to.code else from.code,
        rightCode = if (inverted) from.code else to.code,
        text = text,
        isDefault = field.input == null && stored != null,
        noStoredRate = stored == null,
        error = field.showErrors && rate == null,
        accountAmountPreview = converted?.let { "≈ " + MoneyFormatter.format(it, to) },
        inverted = inverted,
    )
    return ConvertedAmount(rateField, rate, converted)
}

private fun convert(amountMinor: Long?, from: Currency, to: Currency, rate: Double?): Long? =
    if (amountMinor == null || rate == null) null
    else CurrencyConverter.convertWithRate(amountMinor, from.decimals, to.decimals, rate)
