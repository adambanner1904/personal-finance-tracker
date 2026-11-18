package services

import basespecs.ServiceSpec
import cats.syntax.all.*
import forms.snapshots.{SnapshotEntryData, SnapshotFormData}
import models.{SnapshotCreationResult, SnapshotPage, SnapshotSummary}
import models.SnapshotCreationResult.*
import org.mockito.Mockito.*
import persistence.SnapshotRepository
import org.typelevel.doobie.ConnectionIO

import java.time.LocalDate

class SnapshotServiceSpec extends ServiceSpec:
  private val repo         = mock[SnapshotRepository]
  private lazy val service = new SnapshotService(using xa, repo)
  private val data         = SnapshotFormData(
    LocalDate.of(2026, 5, 10),
    Some("Notes"),
    Seq(SnapshotEntryData(1L, BigDecimal("-12.34"))),
  )

  "SnapshotService" should {
    "return twenty rows and use the extra row to detect another page" in {
      val rows = (0 to 20).map { i =>
        SnapshotSummary(data.date.minusDays(i.toLong), BigDecimal(i))
      }.toList
      when(repo.listPage(validUserId, 2)).thenReturn(rows.pure[ConnectionIO])

      val page = service.list(validUserId, 2)
      page.rows shouldBe rows.take(20)
      page.page shouldBe 2
      page.hasPrevious shouldBe true
      page.hasNext shouldBe true
    }

    "keep a full final page without a next link" in {
      val rows = List.fill(20)(SnapshotSummary(data.date, BigDecimal(0)))
      when(repo.listPage(validUserId, 1)).thenReturn(rows.pure[ConnectionIO])
      service.list(validUserId, 1) shouldBe SnapshotPage(rows, 1, false)
      service.list(validUserId, 1).hasPrevious shouldBe false
    }

    "fall back to the first page when a later page is empty" in {
      val rows = List(SnapshotSummary(data.date, BigDecimal("12.34")))
      when(repo.listPage(validUserId, 99))
        .thenReturn(List.empty[SnapshotSummary].pure[ConnectionIO])
      when(repo.listPage(validUserId, 1)).thenReturn(rows.pure[ConnectionIO])
      service.list(validUserId, 99) shouldBe SnapshotPage(rows, 1, false)
    }

    "return an empty first page for empty history" in {
      when(repo.listPage(validUserId, 1)).thenReturn(List.empty[SnapshotSummary].pure[ConnectionIO])
      service.list(validUserId, 1) shouldBe SnapshotPage(Nil, 1, false)
    }

    "execute creation and preserve each explicit outcome" in {
      val outcomes: List[SnapshotCreationResult] =
        List(Saved(42L), DuplicateDate, AccountsChanged(List.empty), NoActiveAccounts)
      for outcome <- outcomes do
        when(repo.create(validUserId, data)).thenReturn(outcome.pure[ConnectionIO])
        service.create(validUserId, data) shouldBe outcome
      verify(repo, times(outcomes.size)).create(validUserId, data)
    }
  }
