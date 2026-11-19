package persistence

import org.typelevel.doobie.ConnectionIO
import org.typelevel.doobie.implicits.*

private[persistence] object OrderLock:
  // All position and active-membership changes use the same lock, including appends.
  // NO KEY UPDATE still permits foreign-key checks against the owner row.
  def forUser(userId: Long): ConnectionIO[Unit] =
    sql"select id from users where id = $userId for no key update".query[Long].option.map(_ => ())
