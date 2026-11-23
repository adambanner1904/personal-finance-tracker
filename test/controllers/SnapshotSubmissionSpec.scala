package controllers

import basespecs.DbSpec
import implicits.Repository.*
import org.apache.pekko.stream.Materializer
import org.typelevel.doobie.implicits.*
import org.typelevel.doobie.implicits.javatimedrivernative.*
import persistence.{AccountRepository, InstitutionRepository, SessionRepository}
import play.api.mvc.Cookie
import play.api.test.CSRFTokenHelper.*
import play.api.test.FakeRequest
import play.api.test.Helpers.*

import java.time.{LocalDate, ZoneId}

class SnapshotSubmissionSpec extends DbSpec:
  given Materializer               = app.materializer
  private lazy val accountRepo     = inject[AccountRepository]
  private lazy val institutionRepo = inject[InstitutionRepository]
  private lazy val sessionRepo     = inject[SessionRepository]
  private val date                 = LocalDate.now(ZoneId.of("Europe/London")).minusDays(1)

  private def setup(): (Long, Long, Cookie) =
    val userId      = insertTestUser()
    val sessionId   = sessionRepo.insert(userId, validSession.expiresAt).execute
    val institution = institutionRepo.insert("Bank", userId).execute.value
    val account     = accountRepo.insert(institution, userId, "Current", models.Category.LiquidCapital).execute.value
    (userId, account, Cookie("session-id", sessionId.toString))

  private def submission(account: Long, cookie: Cookie, balance: String = "-12.34") =
    FakeRequest(POST, routes.AddSnapshotController.post().url)
      .withCookies(cookie)
      .withFormUrlEncodedBody(
        "date"                 -> date.toString,
        "notes"                -> "Submitted through HTTP",
        "entries[0].accountId" -> account.toString,
        "entries[0].balance"   -> balance,
      )

  private def browserSubmission(account: Long, cookie: Cookie, balance: String = "-12.34") =
    val opened =
      route(app, FakeRequest(GET, routes.AddSnapshotController.get().url).withCookies(cookie)).value
    status(opened) shouldBe OK
    val tokenInput = "<input\\b[^>]*>".r
      .findAllIn(contentAsString(opened))
      .find(_.contains("name=\"csrfToken\""))
      .value
    val token = "value=\"([^\"]+)\"".r.findFirstMatchIn(tokenInput).value.group(1)
    // FakeRequest carries decoded sessions separately from its Cookie header.
    submission(account, cookie, balance)
      .withSession(session(opened).data.toSeq*)
      .withHeaders("Cookie" -> s"${cookie.name}=${cookie.value}", "Csrf-Token" -> token)

  "Snapshot submission through HTTP" should {
    "not expose the former balance reload endpoint" in {
      val (_, account, cookie) = setup()
      val request              = FakeRequest(POST, "/snapshots/new/load")
        .withCookies(cookie)
        .withFormUrlEncodedBody(
          "date"                 -> date.toString,
          "notes"                -> "Must not save",
          "entries[0].accountId" -> account.toString,
          "entries[0].balance"   -> "123.45",
        )
        .withCSRFToken
      status(route(app, request).value) shouldBe NOT_FOUND
      sql"select count(*) from snapshots".query[Long].unique.execute shouldBe 0L
      sql"select count(*) from snapshot_entries".query[Long].unique.execute shouldBe 0L
    }

    "save for the authenticated owner, show success on redirect and reject a repeated date" in {
      val (userId, account, cookie) = setup()
      val result                    = route(app, browserSubmission(account, cookie)).value
      status(result) shouldBe SEE_OTHER
      redirectLocation(result) shouldBe Some(routes.SnapshotController.list().url)
      flash(result).get("success") shouldBe Some("Snapshot created.")
      sql"""
        select s.user_id, s.snapshot_date, s.notes, e.account_id, e.balance
        from snapshots s join snapshot_entries e on e.snapshot_id = s.id
      """.query[(Long, LocalDate, Option[String], Long, BigDecimal)].unique.execute shouldBe
        ((userId, date, Some("Submitted through HTTP"), account, BigDecimal("-12.34")))

      val page = route(
        app,
        FakeRequest(GET, routes.SnapshotController.list().url)
          .withCookies(cookie)
          .withFlash("success" -> flash(result).get("success").value),
      ).value
      status(page) shouldBe OK
      contentAsString(page) should include("Snapshot created.")

      val duplicate = route(app, browserSubmission(account, cookie, "999.99")).value
      status(duplicate) shouldBe BAD_REQUEST
      contentAsString(duplicate) should include("A snapshot already exists for this date.")
      contentAsString(duplicate) should include("value=\"999.99\"")
      sql"select count(*) from snapshots".query[Long].unique.execute shouldBe 1L
      sql"select balance from snapshot_entries"
        .query[BigDecimal]
        .unique
        .execute shouldBe BigDecimal("-12.34")
    }

    "reject missing CSRF even with a valid authenticated session" in {
      val (_, account, cookie) = setup()
      val result               = route(
        app,
        submission(account, cookie).withHeaders("Cookie" -> s"${cookie.name}=${cookie.value}"),
      ).value
      status(result) shouldBe FORBIDDEN
      sql"select count(*) from snapshots".query[Long].unique.execute shouldBe 0L
    }

    "reject foreign and missing accounts without saving a partial snapshot" in {
      val (_, account, cookie) = setup()
      val otherUser            = insertTestUser("other@example.com")
      val institution          = institutionRepo.insert("Other bank", otherUser).execute.value
      val foreign              = accountRepo.insert(institution, otherUser, "Foreign", models.Category.LiquidCapital).execute.value
      val foreignResult        = route(app, submission(foreign, cookie).withCSRFToken).value
      status(foreignResult) shouldBe BAD_REQUEST
      contentAsString(foreignResult) should include("Review the updated list")
      contentAsString(foreignResult) should not include "value=\"-12.34\""
      val duplicateIds = submission(account, cookie).withFormUrlEncodedBody(
        "date"                 -> date.toString,
        "entries[0].accountId" -> account.toString,
        "entries[0].balance"   -> "10",
        "entries[1].accountId" -> account.toString,
        "entries[1].balance"   -> "20",
      )
      status(route(app, duplicateIds.withCSRFToken).value) shouldBe BAD_REQUEST
      val missing = FakeRequest(POST, routes.AddSnapshotController.post().url)
        .withCookies(cookie)
        .withFormUrlEncodedBody("date" -> date.toString)
        .withCSRFToken
      status(route(app, missing).value) shouldBe BAD_REQUEST
      sql"select count(*) from snapshots".query[Long].unique.execute shouldBe 0L
      sql"select count(*) from snapshot_entries".query[Long].unique.execute shouldBe 0L
    }
  }
