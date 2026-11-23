package persistence

import basespecs.DbSpec
import implicits.Repository.*
import java.time.LocalDate
import org.typelevel.doobie.implicits.*
import org.typelevel.doobie.implicits.javatimedrivernative.*

class AccountRepositorySpec extends DbSpec:
  given accountRepo: AccountRepository         = inject[AccountRepository]
  given institutionRepo: InstitutionRepository = inject[InstitutionRepository]

  private def insertInstitution(name: String, userId: Long): Long =
    institutionRepo.insert(name, userId).execute.value

  private def insertSnapshot(userId: Long, date: LocalDate): Long =
    sql"""
      insert into snapshots (user_id, snapshot_date) values ($userId, $date) returning id
    """.query[Long].unique.execute

  private def insertEntry(snapshotId: Long, accountId: Long, balance: BigDecimal): Unit =
    sql"""
      insert into snapshot_entries (snapshot_id, account_id, balance)
      values ($snapshotId, $accountId, $balance)
    """.update.run.execute

  "AccountRepository" should {
    "load the latest strictly earlier balance by snapshot date, retaining accounts without history and enforcing both owners" in {
      val userId             = createUserSession().userId
      val otherUserId        = insertTestUser("other@example.com")
      val halifax            = insertInstitution("Halifax", userId)
      val starling           = insertInstitution("Starling", userId)
      val foreignInstitution = insertInstitution("Other Bank", otherUserId)
      val savings            = accountRepo.insert(halifax, userId, "Savings", models.Category.LiquidCapital).execute.value
      val current            = accountRepo.insert(halifax, userId, "Current", models.Category.LiquidCapital).execute.value
      val noHistory          = accountRepo.insert(starling, userId, "No history", models.Category.LiquidCapital).execute.value
      val futureOnly         = accountRepo.insert(starling, userId, "Future only", models.Category.LiquidCapital).execute.value
      val archived           = accountRepo.insert(halifax, userId, "Archived", models.Category.LiquidCapital).execute.value
      val foreignAccount     =
        accountRepo.insert(foreignInstitution, otherUserId, "Foreign", models.Category.LiquidCapital).execute.value
      accountRepo.archive(archived, userId).execute
      val date    = LocalDate.of(2026, 5, 10)
      val latest  = insertSnapshot(userId, date.minusDays(1))
      val sameDay = insertSnapshot(userId, date)
      val future  = insertSnapshot(userId, date.plusDays(1))
      // Older history entered later must not take precedence over snapshot date.
      val older = insertSnapshot(userId, date.minusDays(10))
      insertEntry(latest, current, BigDecimal("-12.34"))
      insertEntry(older, current, BigDecimal("99.99"))
      insertEntry(sameDay, current, BigDecimal("200"))
      insertEntry(future, current, BigDecimal("300"))
      insertEntry(sameDay, futureOnly, BigDecimal("400"))
      insertEntry(future, futureOnly, BigDecimal("500"))
      insertEntry(older, savings, BigDecimal("0"))
      insertEntry(latest, archived, BigDecimal("600"))
      // The schema permits cross-owner entries; the read must defend both sides.
      insertEntry(latest, foreignAccount, BigDecimal("700"))
      val foreignSnapshot = insertSnapshot(otherUserId, date.minusDays(1))
      insertEntry(foreignSnapshot, current, BigDecimal("800"))
      insertEntry(foreignSnapshot, noHistory, BigDecimal("900"))

      val rows = accountRepo.listWithLatestBalanceBefore(userId, date).execute
      rows.map(row => (row.institutionName, row.account.name, row.latestBalance)) shouldBe List(
        ("Halifax", "Savings", Some(BigDecimal("0"))),
        ("Halifax", "Current", Some(BigDecimal("-12.34"))),
        ("Starling", "No history", None),
        ("Starling", "Future only", None),
      )
      val earlierRows = accountRepo.listWithLatestBalanceBefore(userId, date.minusDays(1)).execute
      earlierRows.find(_.account.id == current).value.latestBalance shouldBe Some(
        BigDecimal("99.99"),
      )
      accountRepo
        .listWithLatestBalanceBefore(userId, date.minusDays(10))
        .execute
        .forall(_.latestBalance.isEmpty) shouldBe true
    }

    "list accounts in institution creation order and account creation order within each institution" in {
      val session    = createUserSession()
      val starlingId = insertInstitution("Starling", session.userId)
      val halifaxId  = insertInstitution("Halifax", session.userId)
      accountRepo.insert(starlingId, session.userId, "Current", models.Category.LiquidCapital).execute.value
      accountRepo.insert(halifaxId, session.userId, "Savings", models.Category.LiquidCapital).execute.value
      accountRepo.insert(halifaxId, session.userId, "Current", models.Category.LiquidCapital).execute.value

      val accounts = accountRepo.list(session.userId).execute

      accounts.map(row => (row.institutionName, row.account.name)) shouldBe List(
        ("Starling", "Current"),
        ("Halifax", "Savings"),
        ("Halifax", "Current"),
      )
    }

    "keep archived accounts separate and restrict all reads and writes to the institution owner" in {
      val session            = createUserSession()
      val institutionId      = insertInstitution("My Bank", session.userId)
      val otherUserId        = insertTestUser("other@example.com")
      val otherInstitutionId = insertInstitution("Other Bank", otherUserId)
      val accountId = accountRepo.insert(institutionId, session.userId, "My Account", models.Category.LiquidCapital).execute.value
      val otherAccountId =
        accountRepo.insert(otherInstitutionId, otherUserId, "Other Account", models.Category.LiquidCapital).execute.value

      accountRepo.findById(accountId, session.userId).execute.value.name shouldBe "My Account"
      accountRepo.update(accountId, session.userId, "Renamed Account", models.Category.HouseDeposit).execute shouldBe true
      accountRepo.archive(accountId, session.userId).execute shouldBe Some("Renamed Account")

      accountRepo.list(session.userId).execute shouldBe empty
      accountRepo.listArchived(session.userId).execute.map(_.account.id) shouldBe List(accountId)
      accountRepo.listArchived(session.userId).execute.map(_.account.name) shouldBe List(
        "Renamed Account",
      )
      accountRepo.findById(otherAccountId, session.userId).execute shouldBe None
      accountRepo.update(otherAccountId, session.userId, "Stolen", models.Category.HouseDeposit).execute shouldBe false
      accountRepo.archive(otherAccountId, session.userId).execute shouldBe None
      accountRepo.unarchive(accountId, session.userId).execute shouldBe Some("Renamed Account")
      accountRepo.list(session.userId).execute.map(_.account.id) shouldBe List(accountId)
    }

    "round-trip all categories, preserve legacy nulls and reject unsupported stored values" in {
      val user = insertTestUser()
      val bank = insertInstitution("Bank", user)
      for category <- models.Category.values do
        val id = accountRepo.insert(bank, user, category.label, category).execute.value
        accountRepo.findById(id, user).execute.value.category shouldBe Some(category)
      val legacy = sql"insert into accounts (institution_id, name, sort_order) values ($bank, 'Legacy', 5) returning id"
        .query[Long].unique.execute
      accountRepo.findById(legacy, user).execute.value.category shouldBe None
      val unsupported = scala.util.Try(
        sql"update accounts set category = 'Unsupported' where id = $legacy".update.run.execute,
      )
      unsupported.isFailure shouldBe true
      unsupported.failed.get.asInstanceOf[java.sql.SQLException].getSQLState shouldBe "23514"
      accountRepo.findById(legacy, user).execute.value.category shouldBe None
    }

    "reject creation under a missing, foreign, or archived institution" in {
      val session               = createUserSession()
      val otherUserId           = insertTestUser("other@example.com")
      val otherInstitutionId    = insertInstitution("Other Bank", otherUserId)
      val archivedInstitutionId = insertInstitution("Archived Bank", session.userId)
      institutionRepo.archive(archivedInstitutionId, session.userId).execute

      accountRepo.insert(999L, session.userId, "Missing Parent", models.Category.LiquidCapital).execute shouldBe None
      accountRepo.insert(otherInstitutionId, session.userId, "Foreign Parent", models.Category.LiquidCapital).execute shouldBe None
      accountRepo
        .insert(archivedInstitutionId, session.userId, "Archived Parent", models.Category.LiquidCapital)
        .execute shouldBe None
    }
  }
