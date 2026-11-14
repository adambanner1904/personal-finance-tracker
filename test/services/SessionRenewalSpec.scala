package services

import basespecs.DbSpec
import config.AppConfig
import implicits.Repository.*
import models.Time
import persistence.SessionRepository

import scala.concurrent.duration.*

class SessionRenewalSpec extends DbSpec:
  private lazy val sessionRepo = inject[SessionRepository]
  private lazy val appConfig = new AppConfig(play.api.Configuration("auth.session.timeToLive" -> "45 minutes"))
  private lazy val authService = new AuthService(appConfig, inject[persistence.UserRepository], sessionRepo, xa)

  "Session renewal" should:
    "persist a new expiry when the session is near expiry" in {
      val sessionId = sessionRepo.insert(insertTestUser(), Time.now + 30.minutes).execute
      val session = sessionRepo.findById(sessionId).execute.value
      val nearExpiry = Time.now + 2.minutes
      sessionRepo.updateExpiryTime(session.sessionId)(nearExpiry).execute
      val before = Time.now

      authService.keepAlive(session.copy(expiresAt = nearExpiry))

      val updated = sessionRepo.findById(session.sessionId).execute.value
      (updated.expiresAt > nearExpiry) shouldBe true
      (updated.expiresAt.value.compareTo((before + appConfig.sessionTimeToLive).value) >= 0) shouldBe true
      (updated.expiresAt.value.compareTo((Time.now + appConfig.sessionTimeToLive).value) <= 0) shouldBe true
    }

    "leave the persisted expiry unchanged outside the renewal window" in {
      val sessionId = sessionRepo.insert(insertTestUser(), Time.now + 30.minutes).execute
      val original = sessionRepo.findById(sessionId).execute.value

      authService.keepAlive(original)

      sessionRepo.findById(sessionId).execute.value.expiresAt shouldBe original.expiresAt
    }
