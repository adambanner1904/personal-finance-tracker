package views.formatters

import java.text.{DecimalFormat, DecimalFormatSymbols}
import java.util.Locale

object Money:
  def format(amount: BigDecimal): String =
    val formatter =
      new DecimalFormat("£#,##0.00;−£#,##0.00", DecimalFormatSymbols.getInstance(Locale.UK))
    formatter.format(amount.bigDecimal)
