package models

enum SnapshotCreationResult:
  case Saved(id: Long)
  case DuplicateDate
  case AccountsChanged(accounts: List[AccountWithInstitution])
  case NoActiveAccounts
