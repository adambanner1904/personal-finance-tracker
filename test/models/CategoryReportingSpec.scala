package models

import forms.accounts.{AddAccountForm, RenameAccountForm}
import org.scalatest.OptionValues
import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec
import views.formatters.Money

import java.time.{Instant, LocalDate}

class CategoryReportingSpec extends AnyWordSpec with Matchers with OptionValues:
  private val now = Instant.parse("2026-01-01T00:00:00Z")
  private def detail(id: Long, entries: SnapshotBalance*) = SnapshotDetail(
    Snapshot(id, 1L, LocalDate.of(2026, 1, id.toInt), None, now, now),
    entries.toList,
  )
  private def entry(id: Long, amount: Int, category: Option[Category]) =
    SnapshotBalance(id, "Bank", s"Account $id", BigDecimal(amount), category)

  "Categories" should {
    "offer exactly the agreed labels and round-trip stable identifiers" in {
      Category.values.map(_.label).toList shouldBe List(
        "Liquid Capital", "Long-term Savings", "House Deposit", "Pension",
      )
      Category.values.foreach(category => Category.fromString(category.key) shouldBe Some(category))
      Category.fromString("SpendingMoney") shouldBe None
      Category.fromString("Liquid Capital") shouldBe None
    }

    "require an explicit valid category for creation and combined edits" in {
      val create = Map("institutionId" -> "1", "name" -> "Savings")
      val edit = Map("name" -> "Savings")
      for invalid <- List("", "Other", "SpendingMoney") do
        AddAccountForm.addAccountForm.bind(create + ("category" -> invalid)).hasErrors shouldBe true
        RenameAccountForm.renameAccountForm.bind(edit + ("category" -> invalid)).hasErrors shouldBe true
      AddAccountForm.addAccountForm.bind(create).hasErrors shouldBe true
      RenameAccountForm.renameAccountForm.bind(edit).hasErrors shouldBe true
      Category.values.foreach { category =>
        AddAccountForm.addAccountForm.bind(create + ("category" -> category.key))
          .value.value.category shouldBe category
        RenameAccountForm.renameAccountForm.bind(edit + ("category" -> category.key))
          .value.value.category shouldBe category
      }
    }
  }

  "Snapshot category reporting" should {
    "include Pension, negative balances and empty categories, reconciling to the total" in {
      val saved = detail(1,
        entry(1, 100, Some(Category.LiquidCapital)),
        entry(2, -20, Some(Category.LiquidCapital)),
        entry(3, 200, Some(Category.Pension)),
      )
      saved.categoryTotals.value.toMap shouldBe Map(
        Category.LiquidCapital -> BigDecimal(80),
        Category.LongTermSavings -> BigDecimal(0),
        Category.HouseDeposit -> BigDecimal(0),
        Category.Pension -> BigDecimal(200),
      )
      saved.categoryTotals.value.map(_._2).sum shouldBe saved.total
    }

    "withhold breakdowns and comparisons when either snapshot is unclassified" in {
      val unclassified = detail(1, entry(1, 100, None))
      val current = detail(2, entry(2, 200, Some(Category.Pension)))
      unclassified.total shouldBe BigDecimal(100)
      unclassified.categoryTotals shouldBe None
      val overview = SnapshotOverview(Some(current), Some(unclassified))
      overview.totalChange shouldBe Some(BigDecimal(100))
      overview.totalPercentageChange shouldBe Some(BigDecimal(100))
      overview.categoryPercentageChanges shouldBe empty
      overview.categoryChanges shouldBe None
      overview.unclassifiedAccounts.map(_.accountId) shouldBe List(1L)
      SnapshotOverview(Some(unclassified), Some(current)).categoryChanges shouldBe None
    }

    "compute percentages only for positive starting balances without hiding monetary changes" in {
      val previous = detail(1,
        entry(1, -100, Some(Category.LiquidCapital)),
        entry(2, 100, Some(Category.Pension)),
      )
      val current = detail(2,
        entry(1, -50, Some(Category.LiquidCapital)),
        entry(2, 100, Some(Category.Pension)),
        entry(3, 50, Some(Category.HouseDeposit)),
      )
      val overview = SnapshotOverview(Some(current), Some(previous))
      overview.totalChange shouldBe Some(BigDecimal(100))
      overview.totalPercentageChange shouldBe None
      overview.categoryPercentageChanges shouldBe Map(Category.Pension -> BigDecimal(0))
      overview.categoryChanges.value.toMap.apply(Category.LiquidCapital) shouldBe BigDecimal(50)
      SnapshotOverview(Some(current), Some(detail(1, entry(1, -100, Some(Category.LiquidCapital)))))
        .totalPercentageChange shouldBe None
    }

    "calculate signed differences without inventing missing comparisons" in {
      val previous = detail(1, entry(1, 100, Some(Category.LiquidCapital)))
      val current = detail(2,
        entry(1, 80, Some(Category.LiquidCapital)),
        entry(2, 50, Some(Category.Pension)),
      )
      val overview = SnapshotOverview(Some(current), Some(previous))
      overview.totalChange shouldBe Some(BigDecimal(30))
      overview.categoryChanges.value.toMap shouldBe Map(
        Category.LiquidCapital -> BigDecimal(-20),
        Category.LongTermSavings -> BigDecimal(0),
        Category.HouseDeposit -> BigDecimal(0),
        Category.Pension -> BigDecimal(50),
      )
      SnapshotOverview(Some(current), None).totalChange shouldBe None
      SnapshotOverview(Some(current), None).categoryChanges shouldBe None
      SnapshotOverview(None, None).totalChange shouldBe None
      Money.signed(BigDecimal(30)) shouldBe "+£30.00"
      Money.signed(BigDecimal(-20)) shouldBe "−£20.00"
      Money.signed(BigDecimal(0)) shouldBe "£0.00"
    }
  }
