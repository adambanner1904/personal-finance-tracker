package controllers

import basespecs.DbSpec
import forms.snapshots.{SnapshotEntryData, SnapshotFormData}
import implicits.Repository.*
import models.SnapshotCreationResult.Saved
import persistence.{AccountRepository, InstitutionRepository, SessionRepository, SnapshotRepository}
import play.api.mvc.Cookie
import play.api.test.CSRFTokenHelper.*
import play.api.test.FakeRequest
import play.api.test.Helpers.*

import java.time.{LocalDate, ZoneId}

class NavigationSpec extends DbSpec:
  private lazy val institutions = inject[InstitutionRepository]
  private lazy val accounts     = inject[AccountRepository]
  private lazy val snapshots    = inject[SnapshotRepository]
  private lazy val sessions     = inject[SessionRepository]

  private case class Fixture(cookie: Cookie, institution: Long, account: Long, snapshot: Long)

  private def setup(): Fixture =
    val user            = insertTestUser()
    val session         = sessions.insert(user, validSession.expiresAt).execute
    val institution     = institutions.insert("Bank", user).execute.value
    val account         = accounts.insert(institution, user, "Current", models.Category.LiquidCapital).execute.value
    val Saved(snapshot) = snapshots
      .create(
        user,
        SnapshotFormData(
          LocalDate.now(ZoneId.of("Europe/London")).minusDays(1),
          None,
          Seq(SnapshotEntryData(account, BigDecimal("12.34"))),
        ),
      )
      .execute: @unchecked
    Fixture(Cookie("session-id", session.toString), institution, account, snapshot)

  private def assertActive(html: String, label: String): Unit =
    val activeLabels = "<a\\b([^>]*)>([^<]+)</a>".r
      .findAllMatchIn(html)
      .filter { link =>
        val classes =
          "class=\"([^\"]*)\"".r.findFirstMatchIn(link.group(1)).map(_.group(1)).getOrElse("")
        classes.split("\\s+").contains("is-active")
      }
      .map(_.group(2))
      .toList
    activeLabels shouldBe List(label)
    html should include("href=\"/home\"")
    html should not include "/dashboard"

  "Header navigation through HTTP" should {
    "highlight the section on every authenticated page, including archived and snapshot subpages" in {
      val f     = setup()
      val pages = List(
        routes.HomeController.home().url                          -> "Dashboard",
        routes.SnapshotController.list().url                      -> "Snapshots",
        routes.SnapshotController.list(Some("2")).url             -> "Snapshots",
        routes.AddSnapshotController.get().url                    -> "Snapshots",
        routes.SnapshotController.detail(f.snapshot).url          -> "Snapshots",
        routes.SnapshotController.edit(f.snapshot).url            -> "Snapshots",
        routes.SnapshotController.confirmDelete(f.snapshot).url   -> "Snapshots",
        routes.AccountsController.list().url                      -> "Accounts",
        routes.AccountsController.detail(f.account).url           -> "Accounts",
        routes.AccountsController.archived().url                  -> "Accounts",
        routes.AddAccountController.get().url                     -> "Accounts",
        routes.RenameAccountController.get(f.account).url         -> "Accounts",
        routes.InstitutionsController.list().url                  -> "Institutions",
        routes.InstitutionsController.detail(f.institution).url    -> "Institutions",
        routes.InstitutionsController.archived().url              -> "Institutions",
        routes.AddInstitutionController.get().url                 -> "Institutions",
        routes.RenameInstitutionController.get(f.institution).url -> "Institutions",
      )
      for (url, label) <- pages do
        withClue(s"$url: ") {
          val result = route(app, FakeRequest(GET, url).withCookies(f.cookie)).value
          status(result) shouldBe OK
          assertActive(contentAsString(result), label)
        }
    }

    "keep the section highlighted when forms render validation errors" in {
      val f               = setup()
      val invalidName     = Seq("name" -> "")
      val invalidSnapshot = Seq(
        "date"                 -> "not-a-date",
        "notes"                -> "Keep notes",
        "entries[0].accountId" -> f.account.toString,
        "entries[0].balance"   -> "12.34",
      )
      val submissions = List(
        (routes.AddInstitutionController.post().url, "Institutions", invalidName),
        (routes.RenameInstitutionController.post(f.institution).url, "Institutions", invalidName),
        (
          routes.AddAccountController.post().url,
          "Accounts",
          invalidName :+ ("institutionId" -> f.institution.toString),
        ),
        (routes.RenameAccountController.post(f.account).url, "Accounts", invalidName),
        (routes.AddSnapshotController.post().url, "Snapshots", invalidSnapshot),
        (routes.SnapshotController.save(f.snapshot).url, "Snapshots", invalidSnapshot),
      )
      for (url, label, fields) <- submissions do
        withClue(s"$url: ") {
          val request = FakeRequest(POST, url)
            .withCookies(f.cookie)
            .withFormUrlEncodedBody(fields*)
            .withCSRFToken
          val result = route(app, request).value
          status(result) shouldBe BAD_REQUEST
          assertActive(contentAsString(result), label)
        }
    }
  }
