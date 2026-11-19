package models

enum ReorderResult:
  case Saved(ids: List[Long])
  case InvalidOrder, NotFound
