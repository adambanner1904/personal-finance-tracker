package persistence

import basespecs.DbSpec
import implicits.Repository.*

class AccountRepositorySpec extends DbSpec:
  given accountRepo: AccountRepository = inject[AccountRepository]
  given institutionRepo: InstitutionRepository = inject[InstitutionRepository]

  private def insertInstitution(name: String, userId: Long): Long =
    institutionRepo.insert(name, userId).execute.value

  "AccountRepository" should {
    "list accounts for the user with their institution, ordered by institution and account name" in {
      val session = createUserSession()
      val starlingId = insertInstitution("Starling", session.userId)
      val halifaxId = insertInstitution("Halifax", session.userId)
      accountRepo.insert(starlingId, session.userId, "Current").execute.value
      accountRepo.insert(halifaxId, session.userId, "Savings").execute.value
      accountRepo.insert(halifaxId, session.userId, "Current").execute.value

      val accounts = accountRepo.list(session.userId).execute

      accounts.map(row => (row.institutionName, row.account.name)) shouldBe List(
        ("Halifax", "Current"),
        ("Halifax", "Savings"),
        ("Starling", "Current"),
      )
    }

    "keep archived accounts separate and restrict all reads and writes to the institution owner" in {
      val session = createUserSession()
      val institutionId = insertInstitution("My Bank", session.userId)
      val otherUserId = insertTestUser("other@example.com")
      val otherInstitutionId = insertInstitution("Other Bank", otherUserId)
      val accountId = accountRepo.insert(institutionId, session.userId, "My Account").execute.value
      val otherAccountId = accountRepo.insert(otherInstitutionId, otherUserId, "Other Account").execute.value

      accountRepo.findById(accountId, session.userId).execute.value.name shouldBe "My Account"
      accountRepo.rename(accountId, session.userId, "Renamed Account").execute shouldBe true
      accountRepo.archive(accountId, session.userId).execute shouldBe Some("Renamed Account")

      accountRepo.list(session.userId).execute shouldBe empty
      accountRepo.listArchived(session.userId).execute.map(_.account.id) shouldBe List(accountId)
      accountRepo.listArchived(session.userId).execute.map(_.account.name) shouldBe List("Renamed Account")
      accountRepo.findById(otherAccountId, session.userId).execute shouldBe None
      accountRepo.rename(otherAccountId, session.userId, "Stolen").execute shouldBe false
      accountRepo.archive(otherAccountId, session.userId).execute shouldBe None
      accountRepo.unarchive(accountId, session.userId).execute shouldBe Some("Renamed Account")
      accountRepo.list(session.userId).execute.map(_.account.id) shouldBe List(accountId)
    }

    "reject creation under a missing, foreign, or archived institution" in {
      val session = createUserSession()
      val otherUserId = insertTestUser("other@example.com")
      val otherInstitutionId = insertInstitution("Other Bank", otherUserId)
      val archivedInstitutionId = insertInstitution("Archived Bank", session.userId)
      institutionRepo.archive(archivedInstitutionId, session.userId).execute

      accountRepo.insert(999L, session.userId, "Missing Parent").execute shouldBe None
      accountRepo.insert(otherInstitutionId, session.userId, "Foreign Parent").execute shouldBe None
      accountRepo.insert(archivedInstitutionId, session.userId, "Archived Parent").execute shouldBe None
    }
  }
