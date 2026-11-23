package models

import org.typelevel.doobie.util.meta.Meta
import play.api.data.Forms.text
import play.api.data.Mapping

// Stored identifiers are deliberately independent of user-facing labels.
enum Category(val key: String, val label: String):
  case LiquidCapital extends Category("LiquidCapital", "Liquid Capital")
  case LongTermSavings extends Category("LongTermSavings", "Long-term Savings")
  case HouseDeposit extends Category("HouseDeposit", "House Deposit")
  case Pension extends Category("Pension", "Pension")

object Category:
  def fromString(value: String): Option[Category] = values.find(_.key == value)

  val options: Seq[(String, String)] = values.toSeq.map(category => category.key -> category.label)

  val formMapping: Mapping[Category] = text
    .verifying("Choose a category.", value => fromString(value).isDefined)
    .transform(value => fromString(value).get, _.key)

  given Meta[Category] = Meta[String].imap(value =>
    fromString(value).getOrElse(throw new IllegalArgumentException(s"Unknown category: $value"))
  )(_.key)
