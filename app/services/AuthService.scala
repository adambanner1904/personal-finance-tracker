package services

import config.AppConfig
import implicits.Repository.*
import models.*
import models.db.Transactor
import models.errors.*
import persistence.{SessionRepository, UserRepository}

import java.util.UUID
import javax.inject.{Inject, Singleton}

import scala.concurrent.duration.*

import org.mindrot.jbcrypt.BCrypt
import org.typelevel.doobie.ConnectionIO

@Singleton
class AuthService @Inject() (
  appConfig: AppConfig,
  userRepo: UserRepository,
  sessionRepo: SessionRepository,
  xa: Transactor,
):
  import AuthService.*
  private given Transactor = xa

  def createUser(email: String, password: String): Either[SignUpError, UUID] =
    EmailAddress.from(email).left.map(SignUpError.InvalidEmail(_)).flatMap { validEmail =>
      val passwordHash = hash(password)
      val signup: ConnectionIO[Either[SignUpError, UUID]] =
        userRepo.insert(validEmail, passwordHash).flatMap {
          case Left(error) =>
            cats.free.Free.pure(Left(error))
          case Right(userId) =>
            sessionRepo.insert(userId, Time.now + appConfig.sessionTimeToLive).map(Right(_))
        }
      signup.execute
    }

  // Can be None if not present in table
  def getSession(sessionId: UUID): Option[Session] =
    sessionRepo.findById(sessionId).execute

  def deleteSession(sessionId: UUID): Unit =
    sessionRepo.deleteById(sessionId).execute

  def loginUser(email: String, password: String): Either[LoginError, UUID] =
    for
      validEmail <- EmailAddress.from(email).left.map(LoginError.InvalidEmail(_))
      user       <- userRepo
        .findByEmail(validEmail)
        .execute
        .toRight(LoginError.InvalidCredentials)
      _ <- Either.cond(
        passwordsMatch(password, user.passwordHash),
        (),
        LoginError.InvalidCredentials,
      )
      sessionId = sessionRepo
        .insert(user.id, Time.now + appConfig.sessionTimeToLive)
        .execute
    yield sessionId

  def keepAlive(session: Session): Unit =
    if session.expiresAt - Time.now <= 5.minutes
    then
      sessionRepo
        .updateExpiryTime(session.sessionId)(Time.now + appConfig.sessionTimeToLive)
        .execute

object AuthService:

  def hash(password: String) =
    BCrypt.hashpw(password, BCrypt.gensalt())

  def passwordsMatch(givenPassword: String, userPasswordHash: String) =
    BCrypt.checkpw(givenPassword, userPasswordHash)
