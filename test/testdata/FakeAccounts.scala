package testdata

import models.{Account, AccountWithInstitution, Time}

trait FakeAccounts:
  val currentAccount = Account(
    id = 1L,
    institutionId = 1L,
    name = "Current Account",
    category = Some(models.Category.LiquidCapital),
    archivedAt = None,
    createdAt = Time.now,
    updatedAt = Time.now,
  )

  val archivedAccount = currentAccount.copy(
    id = 2L,
    name = "Archived Account",
    archivedAt = Some(Time.now),
  )

  val currentAccountWithInstitution =
    AccountWithInstitution(currentAccount, "Halifax")

  val archivedAccountWithInstitution =
    AccountWithInstitution(archivedAccount, "Halifax")
