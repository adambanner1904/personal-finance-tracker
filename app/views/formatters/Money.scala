package views.formatters

import java.text.{DecimalFormat, DecimalFormatSymbols}
import java.util.Locale

object Money:
  def signed(amount: BigDecimal): String =
    if amount > 0 then s"+${format(amount)}" else format(amount)

  def format(amount: BigDecimal): String =
    val formatter =
      new DecimalFormat("£#,##0.00;−£#,##0.00", DecimalFormatSymbols.getInstance(Locale.UK))
    formatter.format(amount.bigDecimal)
