package persistence

import cats.syntax.all.*
import forms.snapshots.SnapshotFormData
import models.{SnapshotCreationResult, SnapshotPage, SnapshotSummary}
import models.SnapshotCreationResult.*
import org.typelevel.doobie.ConnectionIO
import org.typelevel.doobie.implicits.*
import org.typelevel.doobie.implicits.javatimedrivernative.*

import javax.inject.{Inject, Singleton}

@Singleton
class SnapshotRepository @Inject() (accountRepo: AccountRepository):

  // Include one extra snapshot so callers can determine whether another page exists.
  def listPage(userId: Long, page: Int): ConnectionIO[List[SnapshotSummary]] =
    val offset = (page.toLong - 1L) * SnapshotPage.pageSize
    val limit  = SnapshotPage.pageSize + 1
    sql"""
      with selected_snapshots as (
        select id, snapshot_date
        from snapshots
        where user_id = $userId
        order by snapshot_date desc
        limit $limit offset $offset
      )
      select s.snapshot_date, sum(e.balance)
      from selected_snapshots s
      join snapshot_entries e on e.snapshot_id = s.id
      group by s.id, s.snapshot_date
      order by s.snapshot_date desc
    """.query[SnapshotSummary].to[List]

  def create(userId: Long, data: SnapshotFormData): ConnectionIO[SnapshotCreationResult] =
    for
      // Stabilize eligibility, including newly inserted accounts, until the whole snapshot commits.
      // SHARE permits concurrent snapshot saves but briefly blocks institution/account writes.
      _        <- sql"LOCK TABLE institutions, accounts IN SHARE MODE".update.run
      accounts <- accountRepo.list(userId)
      ids = data.entries.map(_.accountId)
      result <-
        if accounts.isEmpty then NoActiveAccounts.pure[ConnectionIO]
        else if ids.distinct.size != ids.size || ids.toSet != accounts.map(_.account.id).toSet then
          AccountsChanged(accounts).pure[ConnectionIO]
        else
          sql"""
            insert into snapshots (user_id, snapshot_date, notes)
            values ($userId, ${data.date}, ${data.notes})
            on conflict (user_id, snapshot_date) do nothing
            returning id
          """.query[Long].option.flatMap {
            case None             => DuplicateDate.pure[ConnectionIO]
            case Some(snapshotId) =>
              data.entries
                .traverse_ { entry =>
                  sql"""
                  insert into snapshot_entries (snapshot_id, account_id, balance)
                  values ($snapshotId, ${entry.accountId}, ${entry.balance})
                """.update.run
                }
                .as(Saved(snapshotId))
          }
    yield result
