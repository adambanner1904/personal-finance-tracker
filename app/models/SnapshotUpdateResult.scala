package models

enum SnapshotUpdateResult:
  case Saved, NotFound, DuplicateDate, InvalidEntries
