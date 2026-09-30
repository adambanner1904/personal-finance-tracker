package persistence

import models.{Account, AccountWithInstitution, Time}

import javax.inject.{Inject, Singleton}

import org.typelevel.doobie.ConnectionIO
import org.typelevel.doobie.implicits.*

@Singleton
class AccountRepository @Inject():

  def list(userId: Long): ConnectionIO[List[AccountWithInstitution]] =
    sql"""
        select a.id, a.institution_id, a.name, a.archived_at, a.created_at, a.updated_at, i.name
        from accounts a
        join institutions i on i.id = a.institution_id
        where i.user_id = $userId
          and a.archived_at is null
        order by i.name, a.name
    """.query[(Long, Long, String, Option[Time], Time, Time, String)].to[List]
      .map(_.map(toAccountWithInstitution))

  def listArchived(userId: Long): ConnectionIO[List[AccountWithInstitution]] =
    sql"""
        select a.id, a.institution_id, a.name, a.archived_at, a.created_at, a.updated_at, i.name
        from accounts a
        join institutions i on i.id = a.institution_id
        where i.user_id = $userId
          and a.archived_at is not null
        order by i.name, a.name
    """.query[(Long, Long, String, Option[Time], Time, Time, String)].to[List]
      .map(_.map(toAccountWithInstitution))

  def findById(accountId: Long, userId: Long): ConnectionIO[Option[Account]] =
    sql"""
        select a.id, a.institution_id, a.name, a.archived_at, a.created_at, a.updated_at
        from accounts a
        join institutions i on i.id = a.institution_id
        where a.id = $accountId
          and i.user_id = $userId
    """.query[Account].option

  def insert(institutionId: Long, userId: Long, name: String): ConnectionIO[Option[Long]] =
    sql"""
        insert into accounts (institution_id, name)
        select i.id, $name
        from institutions i
        where i.id = $institutionId
          and i.user_id = $userId
          and i.archived_at is null
        returning id
    """.query[Long].option

  def rename(accountId: Long, userId: Long, newName: String): ConnectionIO[Boolean] =
    sql"""
        update accounts a
        set name = $newName
        from institutions i
        where a.institution_id = i.id
          and a.id = $accountId
          and i.user_id = $userId
        returning a.id
    """.query[Long].option.map(_.isDefined)

  def archive(accountId: Long, userId: Long): ConnectionIO[Option[String]] =
    sql"""
        update accounts a
        set archived_at = ${Time.now}
        from institutions i
        where a.institution_id = i.id
          and a.id = $accountId
          and i.user_id = $userId
        returning a.name
    """.query[String].option

  def unarchive(accountId: Long, userId: Long): ConnectionIO[Option[String]] =
    sql"""
        update accounts a
        set archived_at = null
        from institutions i
        where a.institution_id = i.id
          and a.id = $accountId
          and i.user_id = $userId
        returning a.name
    """.query[String].option

  private def toAccountWithInstitution(
    row: (Long, Long, String, Option[Time], Time, Time, String)
  ): AccountWithInstitution =
    val (id, institutionId, name, archivedAt, createdAt, updatedAt, institutionName) = row
    AccountWithInstitution(
      Account(id, institutionId, name, archivedAt, createdAt, updatedAt),
      institutionName,
    )
