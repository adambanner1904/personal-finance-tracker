package persistence

import models.*

import java.util.UUID

import org.typelevel.doobie.ConnectionIO
import org.typelevel.doobie.implicits.*
import org.typelevel.doobie.postgres.implicits.*

@javax.inject.Singleton
class SessionRepository:
  def insert(userId: Long, expiresAt: Time): ConnectionIO[UUID] =
    sql"""
        insert into user_sessions (user_id, expires_at) 
        values ($userId, $expiresAt)
        returning session_id
    """
      .query[UUID]
      .unique

  def findById(sessionId: UUID): ConnectionIO[Option[Session]] =
    sql"""
        select * 
        from user_sessions 
        where session_id = $sessionId
    """
      .query[Session]
      .option

  def updateExpiryTime(sessionId: UUID)(newExpiryTime: Time): ConnectionIO[Unit] =
    sql"""
        update user_sessions 
        set expires_at = $newExpiryTime 
        where session_id = $sessionId
    """.update.run
      .map(_ => ())

  def deleteById(sessionId: UUID): ConnectionIO[Unit] =
    sql"""
        delete from user_sessions 
        where session_id = $sessionId
    """.update.run
      .map(_ => ())
