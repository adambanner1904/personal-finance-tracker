package views.formatters

import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec

class MoneySpec extends AnyWordSpec with Matchers:
  "Money.format" should {
    "show pounds and exactly two decimal places" in {
      Money.format(BigDecimal(0)) shouldBe "£0.00"
      Money.format(BigDecimal("12")) shouldBe "£12.00"
      Money.format(BigDecimal("12.3")) shouldBe "£12.30"
      Money.format(BigDecimal("0.01")) shouldBe "£0.01"
    }

    "group thousands and put the minus sign before the pound sign" in {
      Money.format(BigDecimal("1234.56")) shouldBe "£1,234.56"
      Money.format(BigDecimal("-1234.56")) shouldBe "−£1,234.56"
      Money.format(BigDecimal("-0.01")) shouldBe "−£0.01"
    }

    "preserve decimal precision for large amounts and totals" in {
      Money.format(BigDecimal("999999999999.99")) shouldBe "£999,999,999,999.99"
      Money.format(BigDecimal("-999999999999.99")) shouldBe "−£999,999,999,999.99"
      Money.format(BigDecimal("1999999999999.98")) shouldBe "£1,999,999,999,999.98"
    }
  }
