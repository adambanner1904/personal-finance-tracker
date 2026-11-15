package services

import basespecs.ServiceSpec
import cats.syntax.all.*
import forms.snapshots.{SnapshotEntryData, SnapshotFormData}
import models.SnapshotCreationResult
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
    "execute creation and preserve each explicit outcome" in {
      val outcomes: List[SnapshotCreationResult] =
        List(Saved(42L), DuplicateDate, AccountsChanged(List.empty), NoActiveAccounts)
      for outcome <- outcomes do
        when(repo.create(validUserId, data)).thenReturn(outcome.pure[ConnectionIO])
        service.create(validUserId, data) shouldBe outcome
      verify(repo, times(outcomes.size)).create(validUserId, data)
    }
  }
