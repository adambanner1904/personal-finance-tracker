package persistence

import cats.syntax.all.*
import models.{Institution, ReorderResult, Time}
import models.errors.AddInstitutionError

import javax.inject.{Inject, Singleton}

import org.typelevel.doobie.ConnectionIO
import org.typelevel.doobie.implicits.*
import org.typelevel.doobie.postgres.*

@Singleton
class InstitutionRepository @Inject():

  def list(userId: Long): ConnectionIO[List[Institution]] =
    sql"""
        select id, user_id, name, archived_at, created_at, updated_at
        from institutions
        where user_id = $userId
        and archived_at is null
        order by sort_order, id
    """.query[Institution].to[List]

  def listArchived(userId: Long): ConnectionIO[List[Institution]] =
    sql"""
        select id, user_id, name, archived_at, created_at, updated_at
        from institutions
        where user_id = $userId
        and archived_at is not null
        order by sort_order, id
    """.query[Institution].to[List]

  def findById(id: Long, userId: Long): ConnectionIO[Option[Institution]] =
    sql"""
        select id, user_id, name, archived_at, created_at, updated_at
        from institutions
        where id = $id
          and user_id = $userId
    """.query[Institution].option

  def insert(name: String, userId: Long): ConnectionIO[Either[AddInstitutionError, Long]] =
    OrderLock.forUser(userId) *> sql"""
        insert into institutions (user_id, name, sort_order)
        select $userId, $name, coalesce(max(sort_order), 0) + 1
        from institutions where user_id = $userId
        returning id
    """
      .query[Long]
      .unique
      .attemptSomeSqlState:
        case sqlstate.class23.UNIQUE_VIOLATION => AddInstitutionError.InstitutionAlreadyExists(name)

  def reorder(userId: Long, ids: Seq[Long]): ConnectionIO[ReorderResult] =
    for
      _    <- OrderLock.forUser(userId)
      rows <- sql"""
        select id, sort_order from institutions
        where user_id = $userId and archived_at is null
        order by sort_order, id
      """.query[(Long, Long)].to[List]
      result <-
        if ids.distinct.size != ids.size || ids.toSet != rows.map(_._1).toSet then
          ReorderResult.InvalidOrder.pure[ConnectionIO]
        else
          ids.toList
            .zip(rows.map(_._2))
            .traverse_ { (id, position) =>
              sql"update institutions set sort_order = $position where id = $id and user_id = $userId".update.run
            }
            .as(ReorderResult.Saved(ids.toList))
    yield result

  def archive(institutionId: Long, userId: Long): ConnectionIO[String] =
    OrderLock.forUser(userId) *> sql"""
        update institutions set archived_at = ${Time.now} 
        where id = $institutionId
          and user_id = $userId
        returning name
    """.query[String].unique

  def unarchive(institutionId: Long, userId: Long): ConnectionIO[String] =
    OrderLock.forUser(userId) *> sql"""
        update institutions set archived_at = null 
        where id = $institutionId 
        and user_id = $userId
        returning name
    """.query[String].unique

  def rename(institutionId: Long, userId: Long)(newName: String): ConnectionIO[Long] =
    sql"""
        update institutions set name = $newName
        where id = $institutionId 
          and user_id = $userId
        returning id
    """.query[Long].unique
