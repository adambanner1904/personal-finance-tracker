package services

import basespecs.DbSpec
import config.AppConfig
import implicits.Repository.*
import models.{EmailAddress, Session, Time}
import models.errors.SignUpError
import persistence.{SessionRepository, UserRepository}

import java.util.UUID
import scala.concurrent.duration.*
import org.typelevel.doobie.ConnectionIO
import org.typelevel.doobie.implicits.*

class AuthSessionSpec extends DbSpec:
  private lazy val userRepo = inject[UserRepository]
  private lazy val sessionRepo = inject[SessionRepository]
  private lazy val appConfig = new AppConfig(play.api.Configuration("auth.session.timeToLive" -> "45 minutes"))
  private lazy val authService = new AuthService(appConfig, userRepo, sessionRepo, xa)

  private def assertConfiguredExpiry(session: Session, before: Time): Unit =
    // PostgreSQL stores timestamps at microsecond precision.
    (session.expiresAt.value.compareTo((before + 45.minutes - 1.second).value) >= 0) shouldBe true
    (session.expiresAt.value.compareTo((Time.now + 45.minutes + 1.second).value) <= 0) shouldBe true

  private def sessionCount: Long =
    sql"select count(*) from user_sessions".query[Long].unique.execute

  "Authentication sessions" should:
    "create both the user and initial session with the configured lifetime" in {
      val before = Time.now
      val sessionId = authService.createUser("signup@example.com", "password123").value
      val user = userRepo.findByEmail(EmailAddress.from("signup@example.com").value).execute.value
      val session = sessionRepo.findById(sessionId).execute.value

      session.userId shouldBe user.id
      sessionCount shouldBe 1L
      assertConfiguredExpiry(session, before)
    }

    "preserve the duplicate-email error without creating another session" in {
      authService.createUser("duplicate@example.com", "password123").isRight shouldBe true

      authService.createUser("duplicate@example.com", "password123") shouldBe Left(SignUpError.EmailAlreadyUsed)
      sessionCount shouldBe 1L
    }

    "roll back the user insert when initial session insertion fails" in {
      val failure = new RuntimeException("Session insertion failed")
      val failingSessionRepo = new SessionRepository:
        override def insert(userId: Long, expiresAt: Time): ConnectionIO[UUID] =
          org.typelevel.doobie.free.connection.raiseError(failure)
      val failingService = new AuthService(appConfig, userRepo, failingSessionRepo, xa)

      val thrown = intercept[RuntimeException] {
        failingService.createUser("rollback@example.com", "password123")
      }

      thrown shouldBe failure
      userRepo.findByEmail(EmailAddress.from("rollback@example.com").value).execute shouldBe None
      sessionCount shouldBe 0L
    }

    "create a login session with the configured lifetime" in {
      val email = EmailAddress.from("login@example.com").value
      val userId = userRepo.insert(email, AuthService.hash("password123")).execute.value
      val before = Time.now

      val sessionId = authService.loginUser(email.value, "password123").value
      val session = sessionRepo.findById(sessionId).execute.value

      session.userId shouldBe userId
      assertConfiguredExpiry(session, before)
    }
