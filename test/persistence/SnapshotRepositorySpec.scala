package persistence

import basespecs.DbSpec
import cats.syntax.all.*
import forms.snapshots.{SnapshotEntryData, SnapshotFormData}
import implicits.Repository.*
import models.SnapshotCreationResult.*
import models.SnapshotSummary
import org.typelevel.doobie.implicits.*
import org.typelevel.doobie.implicits.javatimedrivernative.*
import org.typelevel.doobie.free.connection as FC

import java.time.LocalDate
import java.util.concurrent.{CountDownLatch, TimeUnit}
import scala.concurrent.{Await, Future}
import scala.concurrent.duration.*

class SnapshotRepositorySpec extends DbSpec:
  private lazy val repo            = inject[SnapshotRepository]
  private lazy val accountRepo     = inject[AccountRepository]
  private lazy val institutionRepo = inject[InstitutionRepository]
  private val date                 = LocalDate.of(2026, 5, 10)

  private def setup(): (Long, Long, Long) =
    val userId        = insertTestUser()
    val institutionId = institutionRepo.insert("Bank", userId).execute.value
    val first         = accountRepo.insert(institutionId, userId, "First", models.Category.LiquidCapital).execute.value
    val second        = accountRepo.insert(institutionId, userId, "Second", models.Category.LiquidCapital).execute.value
    (userId, first, second)

  private def data(first: Long, second: Long) = SnapshotFormData(
    date,
    Some("Saved notes"),
    Seq(
      SnapshotEntryData(first, BigDecimal("-12.34")),
      SnapshotEntryData(second, BigDecimal("0")),
    ),
  )

  private def snapshotCount = sql"select count(*) from snapshots".query[Long].unique.execute
  private def entryCount    = sql"select count(*) from snapshot_entries".query[Long].unique.execute

  "SnapshotRepository" should {
    "read and edit owned archived history without changing its recorded accounts" in {
      val (userId, first, second) = setup()
      val Saved(id)               = repo.create(userId, data(first, second)).execute: @unchecked
      accountRepo.archive(first, userId).execute
      val original = repo.findById(id, userId).execute.value
      original.entries.map(_.accountId) shouldBe List(first, second)
      original.entries.map(_.accountName) shouldBe List("First", "Second")
      val changed = data(first, second).copy(date = date.minusDays(1), notes = None)
      repo.update(id, userId, changed).execute shouldBe models.SnapshotUpdateResult.Saved
      val stored = repo.findById(id, userId).execute.value
      stored.snapshot.date shouldBe date.minusDays(1)
      stored.snapshot.notes shouldBe None
      stored.entries.map(_.accountId) shouldBe original.entries.map(_.accountId)
      repo.findById(id, userId + 100).execute shouldBe None
      repo.update(id, userId + 100, changed).execute shouldBe models.SnapshotUpdateResult.NotFound
      repo.delete(id, userId + 100).execute shouldBe false
      repo.delete(id, userId).execute shouldBe true
      repo.findById(id, userId).execute shouldBe None
      entryCount shouldBe 0L
    }

    "roll back metadata and earlier balance updates when a later update fails" in {
      val (userId, first, second) = setup()
      val Saved(id)               = repo.create(userId, data(first, second)).execute: @unchecked
      val original                = repo.findById(id, userId).execute.value
      val invalid                 = data(first, second).copy(
        date = date.minusDays(1),
        notes = Some("Must roll back"),
        entries = Seq(
          SnapshotEntryData(first, BigDecimal(5)),
          SnapshotEntryData(second, BigDecimal("1000000000000")),
        ),
      )
      scala.util.Try(repo.update(id, userId, invalid).execute).isFailure shouldBe true
      repo.findById(id, userId).execute.value shouldBe original
    }

    "sum saved balances precisely and retain archived account and institution history" in {
      val (userId, first, second) = setup()
      repo.create(userId, data(first, second)).execute shouldBe a[Saved]
      repo
        .create(
          userId,
          data(first, second).copy(
            date = date.minusDays(1),
            entries = Seq(
              SnapshotEntryData(first, BigDecimal("12.34")),
              SnapshotEntryData(second, BigDecimal("-12.34")),
            ),
          ),
        )
        .execute shouldBe a[Saved]
      val institution = accountRepo.findById(first, userId).execute.value.institutionId
      accountRepo.archive(first, userId).execute
      accountRepo.archive(second, userId).execute
      inject[InstitutionRepository].archive(institution, userId).execute

      repo.listPage(userId, 1).execute shouldBe List(
        SnapshotSummary(1L, date, BigDecimal("-12.34")),
        SnapshotSummary(2L, date.minusDays(1), BigDecimal("0.00")),
      )
    }

    "page snapshots before aggregating their entries and isolate the owner" in {
      val (userId, first, second) = setup()
      for i <- (0 until 41).reverse do
        repo
          .create(userId, data(first, second).copy(date = date.minusDays(i.toLong)))
          .execute shouldBe a[Saved]
      val otherUser = insertTestUser("list-other@example.com")
      val bank      = inject[InstitutionRepository].insert("Other", otherUser).execute.value
      val account   = accountRepo.insert(bank, otherUser, "Other", models.Category.LiquidCapital).execute.value
      repo
        .create(
          otherUser,
          SnapshotFormData(
            date.plusDays(1),
            None,
            Seq(SnapshotEntryData(account, BigDecimal("999.99"))),
          ),
        )
        .execute shouldBe a[Saved]

      val firstPage = repo.listPage(userId, 1).execute
      firstPage.map(_.date) shouldBe (0 to 20).map(i => date.minusDays(i.toLong)).toList
      firstPage.map(_.total).distinct shouldBe List(BigDecimal("-12.34"))
      repo.listPage(userId, 2).execute.map(_.date) shouldBe
        (20 to 40).map(i => date.minusDays(i.toLong)).toList
      repo.listPage(userId, 3).execute.map(_.date) shouldBe List(date.minusDays(40))
      repo.listPage(userId, 4).execute shouldBe empty
      repo.listPage(userId, Int.MaxValue).execute shouldBe empty
      repo.listPage(otherUser, 1).execute shouldBe
        List(SnapshotSummary(42L, date.plusDays(1), BigDecimal("999.99")))
    }

    "persist the date, optional notes and every precise account balance" in {
      val (userId, first, second) = setup()
      val Saved(id)               = repo.create(userId, data(first, second)).execute: @unchecked
      sql"select user_id, snapshot_date, notes from snapshots where id = $id"
        .query[(Long, LocalDate, Option[String])]
        .unique
        .execute shouldBe ((userId, date, Some("Saved notes")))
      sql"select account_id, balance from snapshot_entries where snapshot_id = $id order by account_id"
        .query[(Long, BigDecimal)]
        .to[List]
        .execute shouldBe List(first -> BigDecimal("-12.34"), second -> BigDecimal("0"))
    }

    "reject a duplicate date without modifying existing values, while permitting another user on that date" in {
      val (userId, first, second) = setup()
      repo.create(userId, data(first, second)).execute shouldBe a[Saved]
      repo
        .create(userId, data(first, second).copy(notes = Some("Replacement")))
        .execute shouldBe DuplicateDate
      snapshotCount shouldBe 1L
      entryCount shouldBe 2L
      sql"select notes from snapshots".query[Option[String]].unique.execute shouldBe Some(
        "Saved notes",
      )

      val otherUser    = insertTestUser("other@example.com")
      val institution  = institutionRepo.insert("Other bank", otherUser).execute.value
      val otherAccount = accountRepo.insert(institution, otherUser, "Other account", models.Category.LiquidCapital).execute.value
      repo
        .create(
          otherUser,
          SnapshotFormData(date, None, Seq(SnapshotEntryData(otherAccount, BigDecimal("1.23")))),
        )
        .execute shouldBe a[Saved]
      snapshotCount shouldBe 2L
    }

    "reject missing, duplicate, unknown, archived and foreign accounts without writing anything" in {
      val (userId, first, second) = setup()
      val otherUser               = insertTestUser("other@example.com")
      val institution             = institutionRepo.insert("Other bank", otherUser).execute.value
      val foreign = accountRepo.insert(institution, otherUser, "Foreign account", models.Category.LiquidCapital).execute.value
      val ownedInstitution = accountRepo.findById(first, userId).execute.value.institutionId
      val archived = accountRepo.insert(ownedInstitution, userId, "Archived account", models.Category.LiquidCapital).execute.value
      accountRepo.archive(archived, userId).execute
      val original   = data(first, second)
      val badEntries = List(
        original.entries.take(1),
        original.entries :+ original.entries.head,
        original.entries :+ SnapshotEntryData(9999999L, BigDecimal("1")),
        original.entries :+ SnapshotEntryData(foreign, BigDecimal("1")),
        original.entries :+ SnapshotEntryData(archived, BigDecimal("1")),
      )
      for entries <- badEntries do
        repo.create(userId, original.copy(entries = entries)).execute shouldBe a[AccountsChanged]
      snapshotCount shouldBe 0L
      entryCount shouldBe 0L
    }

    "require review when accounts are added or archived after the form was opened" in {
      val (userId, first, second) = setup()
      val original                = data(first, second)
      val institution             = accountRepo.findById(first, userId).execute.value.institutionId
      val added  = accountRepo.insert(institution, userId, "New account", models.Category.LiquidCapital).execute.value
      val result = repo.create(userId, original).execute
      result shouldBe a[AccountsChanged]
      result.asInstanceOf[AccountsChanged].accounts.map(_.account.id) should contain(added)
      accountRepo.archive(added, userId).execute
      accountRepo.archive(second, userId).execute
      val changed = repo.create(userId, original).execute.asInstanceOf[AccountsChanged]
      changed.accounts.map(_.account.id) shouldBe List(first)
      snapshotCount shouldBe 0L
    }

    "block snapshots without active accounts" in {
      val userId = insertTestUser()
      repo.create(userId, SnapshotFormData(date, None, Seq.empty)).execute shouldBe NoActiveAccounts
      snapshotCount shouldBe 0L
    }

    "roll back the snapshot and earlier entries when a later entry insert fails" in {
      val (userId, first, second) = setup()
      val invalid                 = data(first, second).copy(entries =
        Seq(
          SnapshotEntryData(first, BigDecimal("12.34")),
          SnapshotEntryData(second, BigDecimal("1000000000000")),
        ),
      )
      // Deliberately bypass HTTP validation to force a failure after the first entry insert.
      val result = scala.util.Try(repo.create(userId, invalid).execute)
      result.isFailure shouldBe true
      snapshotCount shouldBe 0L
      entryCount shouldBe 0L
    }

    "allow only one winner for competing saves on the same user and date" in {
      val (userId, first, second) = setup()
      val results                 = Await.result(
        Future.sequence(List.fill(2)(Future(repo.create(userId, data(first, second)).execute))),
        15.seconds,
      )
      results.count(_.isInstanceOf[Saved]) shouldBe 1
      results.count(_ == DuplicateDate) shouldBe 1
      snapshotCount shouldBe 1L
      entryCount shouldBe 2L
    }

    "hold account eligibility stable until snapshot commit" in {
      val (userId, first, second) = setup()
      val institution             = accountRepo.findById(first, userId).execute.value.institutionId
      val ready                   = new CountDownLatch(1)
      val release                 = new CountDownLatch(1)
      val saving                  = Future {
        (for
          result <- repo.create(userId, data(first, second))
          _      <- FC.delay {
            ready.countDown()
            if !release.await(10, TimeUnit.SECONDS) then
              throw new IllegalStateException("Timed out waiting for test release")
          }
        yield result).execute
      }
      try
        ready.await(10, TimeUnit.SECONDS) shouldBe true
        val mutations = List(
          accountRepo.archive(first, userId).void,
          accountRepo.insert(institution, userId, "Concurrent new account", models.Category.LiquidCapital).void,
        )
        for mutation <- mutations do
          val blocked =
            scala.util.Try((sql"SET LOCAL lock_timeout = '200ms'".update.run *> mutation).execute)
          blocked.isFailure shouldBe true
          blocked.failed.get.asInstanceOf[java.sql.SQLException].getSQLState shouldBe "55P03"
      finally release.countDown()
      Await.result(saving, 15.seconds) shouldBe a[Saved]
      entryCount shouldBe 2L
      accountRepo.archive(first, userId).execute shouldBe Some("First")
    }
  }
