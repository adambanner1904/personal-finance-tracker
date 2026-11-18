package models

import org.typelevel.doobie.util.meta.Meta

enum Category:
  case SpendingMoney, FreeLiquidCapital, LongTermSavings

  def label: String = this match
    case Category.SpendingMoney => "Spending Money"
    case Category.FreeLiquidCapital => "Free Liquid Capital"
    case Category.LongTermSavings => "Long Term Savings"


object Category: 
  def fromString(value: String): Option[Category] = value match
    case "SpendingMoney" => Some(Category.SpendingMoney)
    case "FreeLiquidCapital" => Some(Category.FreeLiquidCapital)
    case "LongTermSavings" => Some(Category.LongTermSavings)
    case _ => None

  given Meta[Category] = Meta[String].imap(fromString(_).get)(_.label)
