package persistence

import cats.syntax.all.*
import models.*

import javax.inject.{Inject, Singleton}
import java.time.LocalDate

import org.typelevel.doobie.ConnectionIO
import org.typelevel.doobie.implicits.*
import org.typelevel.doobie.implicits.javatimedrivernative.*

@Singleton
class AccountRepository @Inject():

  def list(userId: Long): ConnectionIO[List[AccountWithInstitution]] =
    sql"""
        select i.name, a.id, a.institution_id, a.name, a.category, a.archived_at, a.created_at, a.updated_at
        from accounts a
        join institutions i on i.id = a.institution_id
        where i.user_id = $userId
          and a.archived_at is null
        order by i.sort_order, i.id, a.sort_order, a.id
    """
      .query[(String, Account)]
      .to[List]
      .map(_.map(toAccountWithInstitution))

  def listWithLastestBalance(userId: Long): ConnectionIO[List[AccountWithLatestBalance]] =
    sql"""
        select i.name, null, a.id, a.institution_id, a.name, a.category, a.archived_at, a.created_at, a.updated_at
        from accounts as a
        join institutions as i
        on i.id = a.institution_id
        where i.user_id = $userId
          and a.archived_at is null
        order by i.sort_order, i.id, a.sort_order, a.id
    """
      .query[(String, Option[BigDecimal], Account)]
      .to[List]
      .map(_.map(toAccountWithLatestBalance))

  def listWithLatestBalanceBefore(
    userId: Long,
    date: LocalDate,
  ): ConnectionIO[List[AccountWithLatestBalance]] =
    sql"""
        select i.name, latest.balance, a.id, a.institution_id, a.name, a.category, a.archived_at, a.created_at, a.updated_at
        from accounts a
        join institutions i on i.id = a.institution_id
        left join lateral (
          select e.balance
          from snapshot_entries e
          join snapshots s on s.id = e.snapshot_id
          where e.account_id = a.id
            and s.user_id = $userId
            and s.snapshot_date < $date
          order by s.snapshot_date desc
          limit 1
        ) latest on true
        where i.user_id = $userId
          and a.archived_at is null
        order by i.sort_order, i.id, a.sort_order, a.id
    """
      .query[(String, Option[BigDecimal], Account)]
      .to[List]
      .map(_.map(toAccountWithLatestBalance))

  def listArchived(userId: Long): ConnectionIO[List[AccountWithInstitution]] =
    sql"""
        select i.name, a.id, a.institution_id, a.name, a.category, a.archived_at, a.created_at, a.updated_at
        from accounts a
        join institutions i on i.id = a.institution_id
        where i.user_id = $userId
          and a.archived_at is not null
        order by i.sort_order, i.id, a.sort_order, a.id
    """
      .query[(String, Account)]
      .to[List]
      .map(_.map(toAccountWithInstitution))

  def findById(accountId: Long, userId: Long): ConnectionIO[Option[Account]] =
    sql"""
        select a.id, a.institution_id, a.name, a.category, a.archived_at, a.created_at, a.updated_at
        from accounts a
        join institutions i on i.id = a.institution_id
        where a.id = $accountId
          and i.user_id = $userId
    """.query[Account].option

  def insert(institutionId: Long, userId: Long, name: String, category: Category): ConnectionIO[Option[Long]] =
    OrderLock.forUser(userId) *> sql"""
        insert into accounts (institution_id, name, category, sort_order)
        select i.id, $name, $category,
          (select coalesce(max(a.sort_order), 0) + 1 from accounts a where a.institution_id = i.id)
        from institutions i
        where i.id = $institutionId
          and i.user_id = $userId
          and i.archived_at is null
        returning id
    """.query[Long].option

  def reorder(institutionId: Long, userId: Long, ids: Seq[Long]): ConnectionIO[ReorderResult] =
    for
      _     <- OrderLock.forUser(userId)
      owned <- sql"""
        select id from institutions
        where id = $institutionId and user_id = $userId and archived_at is null
      """.query[Long].option
      result <- owned match
        case None    => ReorderResult.NotFound.pure[ConnectionIO]
        case Some(_) =>
          for
            rows <- sql"""
              select id, sort_order from accounts
              where institution_id = $institutionId and archived_at is null
              order by sort_order, id
            """.query[(Long, Long)].to[List]
            saved <-
              if ids.distinct.size != ids.size || ids.toSet != rows.map(_._1).toSet then
                ReorderResult.InvalidOrder.pure[ConnectionIO]
              else
                ids.toList
                  .zip(rows.map(_._2))
                  .traverse_ { (id, position) =>
                    sql"""
                    update accounts a set sort_order = $position from institutions i
                    where a.id = $id and a.institution_id = i.id
                      and i.id = $institutionId and i.user_id = $userId
                  """.update.run
                  }
                  .as(ReorderResult.Saved(ids.toList))
          yield saved
    yield result

  def update(accountId: Long, userId: Long, name: String, category: Category): ConnectionIO[Boolean] =
    sql"""
        update accounts a
        set name = $name, category = $category
        from institutions i
        where a.institution_id = i.id
          and a.id = $accountId
          and i.user_id = $userId
        returning a.id
    """.query[Long].option.map(_.isDefined)

  def archive(accountId: Long, userId: Long): ConnectionIO[Option[String]] =
    OrderLock.forUser(userId) *> sql"""
        update accounts a
        set archived_at = ${Time.now}
        from institutions i
        where a.institution_id = i.id
          and a.id = $accountId
          and i.user_id = $userId
        returning a.name
    """.query[String].option

  def unarchive(accountId: Long, userId: Long): ConnectionIO[Option[String]] =
    OrderLock.forUser(userId) *> sql"""
        update accounts a
        set archived_at = null
        from institutions i
        where a.institution_id = i.id
          and a.id = $accountId
          and i.user_id = $userId
        returning a.name
    """.query[String].option

  private def toAccountWithInstitution(row: (String, Account)): AccountWithInstitution =
    AccountWithInstitution(row._2, row._1)

  private def toAccountWithLatestBalance(
    row: (String, Option[BigDecimal], Account),
  ): AccountWithLatestBalance =
    AccountWithLatestBalance(row._3, row._1, row._2)
