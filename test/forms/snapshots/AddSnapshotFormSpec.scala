package forms.snapshots

import basespecs.UnitSpec
import java.time.LocalDate

class AddSnapshotFormSpec extends UnitSpec:
  private val today = LocalDate.of(2026, 5, 10)
  private val form  = AddSnapshotForm.addSnapshotForm(today)

  private def bind(balance: String, date: String = today.toString) = form.bind(
    Map(
      "date"                 -> date,
      "notes"                -> "Optional notes",
      "entries[0].accountId" -> "1",
      "entries[0].balance"   -> balance,
    ),
  )

  "Snapshot save validation" should {
    "accept zero, negatives, both storage boundaries and historical dates" in {
      for balance <- List("0", "-12.34", "12.3", "999999999999.99", "-999999999999.99") do
        val result = bind(balance, today.minusDays(1).toString)
        result.errors shouldBe empty
        result.get.entries.head.balance shouldBe BigDecimal(balance)
    }

    "reject blank, malformed, over-precision and out-of-range balances without rounding" in {
      for balance <- List("", "not-a-number", "1.234", "1.2300", "1000000000000", "-1000000000000")
      do
        val result = bind(balance)
        result.hasErrors shouldBe true
        result("entries[0].balance").value shouldBe Some(balance)
        result.errors.map(_.key) should contain("entries[0].balance")
    }

    "reject missing, malformed and future dates while accepting today" in {
      bind("0").hasErrors shouldBe false
      bind("0", "2024-02-29").hasErrors shouldBe false
      for date <- List(
          "",
          "2026-13-40",
          "2026-02-30",
          "2025-02-29",
          "2026-04-31",
          "not-a-date",
          today.plusDays(1).toString,
        )
      do bind("0", date).errors.map(_.key) should contain("date")
    }

    "allow absent notes" in {
      form
        .bind(
          Map("date" -> today.toString, "entries[0].accountId" -> "1", "entries[0].balance" -> "0"),
        )
        .get
        .notes shouldBe None
    }

    "keep load validation independent of save-time amount and future-date restrictions" in {
      val loaded = AddSnapshotForm.loadSnapshotForm.bind(
        Map(
          "date"                 -> today.plusDays(1).toString,
          "entries[0].accountId" -> "1",
          "entries[0].balance"   -> "not-a-number",
        ),
      )
      loaded.hasErrors shouldBe false
      loaded.get.entries.head.balance shouldBe "not-a-number"
    }
  }
