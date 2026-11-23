package persistence

import cats.syntax.all.*
import forms.snapshots.SnapshotFormData
import models.{
  Snapshot,
  SnapshotBalance,
  SnapshotCreationResult,
  SnapshotDetail,
  SnapshotPage,
  SnapshotSummary,
  SnapshotUpdateResult,
}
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
      select s.id, s.snapshot_date, sum(e.balance)
      from selected_snapshots s
      join snapshot_entries e on e.snapshot_id = s.id
      group by s.id, s.snapshot_date
      order by s.snapshot_date desc
    """.query[SnapshotSummary].to[List]

  def findById(snapshotId: Long, userId: Long): ConnectionIO[Option[SnapshotDetail]] =
    sql"""
      select s.id, s.user_id, s.snapshot_date, s.notes, s.created_at, s.updated_at,
             a.id, i.name, a.name, e.balance, a.category
      from snapshots s
      join snapshot_entries e on e.snapshot_id = s.id
      join accounts a on a.id = e.account_id
      join institutions i on i.id = a.institution_id and i.user_id = s.user_id
      where s.id = $snapshotId and s.user_id = $userId
      order by i.sort_order, i.id, a.sort_order, a.id
    """.query[(Snapshot, SnapshotBalance)].to[List].map { rows =>
      rows.headOption.map(row => SnapshotDetail(row._1, rows.map(_._2)))
    }

  // One statement keeps the selected snapshots, balances and classifications consistent.
  def latestTwo(userId: Long): ConnectionIO[List[SnapshotDetail]] =
    sql"""
      with selected_snapshots as (
        select id, user_id, snapshot_date, notes, created_at, updated_at
        from snapshots
        where user_id = $userId
        order by snapshot_date desc
        limit 2
      )
      select s.id, s.user_id, s.snapshot_date, s.notes, s.created_at, s.updated_at,
             a.id, i.name, a.name, e.balance, a.category
      from selected_snapshots s
      join snapshot_entries e on e.snapshot_id = s.id
      join accounts a on a.id = e.account_id
      join institutions i on i.id = a.institution_id and i.user_id = s.user_id
      order by s.snapshot_date desc, i.sort_order, i.id, a.sort_order, a.id
    """.query[(Snapshot, SnapshotBalance)].to[List].map { rows =>
      rows.map(_._1).distinct.map { snapshot =>
        SnapshotDetail(snapshot, rows.collect { case (s, entry) if s.id == snapshot.id => entry })
      }
    }

  def update(
    snapshotId: Long,
    userId: Long,
    data: SnapshotFormData,
  ): ConnectionIO[SnapshotUpdateResult] =
    for
      owned <- sql"""
        select id from snapshots
        where id = $snapshotId and user_id = $userId
        for update
      """.query[Long].option
      result <- owned match
        case None    => SnapshotUpdateResult.NotFound.pure[ConnectionIO]
        case Some(_) =>
          for
            accountIds <-
              sql"select account_id from snapshot_entries where snapshot_id = $snapshotId"
                .query[Long]
                .to[List]
            ids = data.entries.map(_.accountId)
            updated <-
              if ids.distinct.size != ids.size || ids.toSet != accountIds.toSet then
                SnapshotUpdateResult.InvalidEntries.pure[ConnectionIO]
              else
                for
                  _ <- sql"""
                    update snapshots set snapshot_date = ${data.date}, notes = ${data.notes}
                    where id = $snapshotId and user_id = $userId
                  """.update.run
                  _ <- data.entries.traverse_ { entry =>
                    sql"""
                      update snapshot_entries e set balance = ${entry.balance}
                      from snapshots s
                      where e.snapshot_id = s.id and s.id = $snapshotId and s.user_id = $userId
                        and e.account_id = ${entry.accountId}
                    """.update.run
                  }
                yield SnapshotUpdateResult.Saved
          yield updated
    yield result

  def delete(snapshotId: Long, userId: Long): ConnectionIO[Boolean] =
    sql"delete from snapshots where id = $snapshotId and user_id = $userId".update.run.map(_ == 1)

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
