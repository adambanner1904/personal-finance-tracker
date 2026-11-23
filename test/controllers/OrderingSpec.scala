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

class OrderingSpec extends DbSpec:
  private lazy val institutions = inject[InstitutionRepository]
  private lazy val accounts     = inject[AccountRepository]
  private lazy val snapshots    = inject[SnapshotRepository]
  private lazy val sessions     = inject[SessionRepository]

  private case class Fixture(
    user: Long,
    cookie: Cookie,
    bank: Long,
    otherBank: Long,
    savings: Long,
    current: Long,
    otherAccount: Long,
  )

  private def setup(email: String = "order@example.com"): Fixture =
    val user      = insertTestUser(email)
    val session   = sessions.insert(user, validSession.expiresAt).execute
    val bank      = institutions.insert("Z Bank", user).execute.value
    val otherBank = institutions.insert("A Bank", user).execute.value
    val savings   = accounts.insert(bank, user, "Savings", models.Category.LiquidCapital).execute.value
    val current   = accounts.insert(bank, user, "Current", models.Category.LiquidCapital).execute.value
    val other     = accounts.insert(otherBank, user, "Other account", models.Category.LiquidCapital).execute.value
    Fixture(user, Cookie("session-id", session.toString), bank, otherBank, savings, current, other)

  private def post(url: String, cookie: Cookie, ids: Seq[Long]) =
    FakeRequest(POST, url)
      .withCookies(cookie)
      .withFormUrlEncodedBody(
        ids.zipWithIndex.map((id, index) => s"ids[$index]" -> id.toString)*,
      )

  private def get(url: String, cookie: Cookie) =
    val response = route(app, FakeRequest(GET, url).withCookies(cookie)).value
    status(response) shouldBe OK
    contentAsString(response)

  private def order(html: String, values: String*): Unit =
    val positions = values.map(html.indexOf)
    positions.foreach(_ should be >= 0)
    positions shouldBe positions.sorted

  "Personal ordering through HTTP" should {
    "render creation order, grouped accounts and controls only on active management pages" in {
      val f               = setup()
      val institutionPage = get(routes.InstitutionsController.list().url, f.cookie)
      order(institutionPage, ">Z Bank</a></td>", ">A Bank</a></td>")
      institutionPage should include("data-order-move=\"-1\"")
      institutionPage should include("class=\"order-handle\"")
      institutionPage should include("name=\"csrfToken\"")
      val accountPage = get(routes.AccountsController.list().url, f.cookie)
      order(
        accountPage,
        s"<h2 id=\"institution-${f.bank}\">Z Bank</h2>",
        ">Savings</a></td>",
        ">Current</a></td>",
        s"<h2 id=\"institution-${f.otherBank}\">A Bank</h2>",
      )
      accountPage should include(routes.AccountsController.reorder(f.bank).url)
      accountPage should include("aria-label=\"Move Savings down\"")
      get(routes.AccountsController.archived().url, f.cookie) should not include "data-ordering"
      get(routes.InstitutionsController.archived().url, f.cookie) should not include "data-ordering"
    }

    "handle empty lists and disable both moves for a single item" in {
      val user    = insertTestUser()
      val session = sessions.insert(user, validSession.expiresAt).execute
      val cookie  = Cookie("session-id", session.toString)
      get(routes.InstitutionsController.list().url, cookie) should include(
        "You don't have any active institutions yet.",
      )
      get(routes.AccountsController.list().url, cookie) should include(
        "You don't have any active accounts yet.",
      )
      val bank = institutions.insert("Only bank", user).execute.value
      accounts.insert(bank, user, "Only account", models.Category.LiquidCapital).execute.value
      for url <- List(
          routes.InstitutionsController.list().url,
          routes.AccountsController.list().url,
        )
      do
        val html = get(url, cookie)
        "<button[^>]*data-order-move=\"[^\"]+\"[^>]*>".r.findAllIn(html).toList match
          case List(up, down) =>
            up should include("disabled")
            down should include("disabled")
          case _ => fail("Expected exactly two movement buttons")
    }

    "persist both orders and use them on creation, edit and historical detail pages" in {
      val f         = setup()
      val date      = LocalDate.now(ZoneId.of("Europe/London")).minusDays(2)
      val Saved(id) = snapshots
        .create(
          f.user,
          SnapshotFormData(
            date,
            Some("History"),
            Seq(
              SnapshotEntryData(f.savings, BigDecimal(11)),
              SnapshotEntryData(f.current, BigDecimal(22)),
              SnapshotEntryData(f.otherAccount, BigDecimal(33)),
            ),
          ),
        )
        .execute: @unchecked
      val savedInstitutions = route(
        app,
        post(
          routes.InstitutionsController.reorder().url,
          f.cookie,
          Seq(f.otherBank, f.bank),
        ).withCSRFToken,
      ).value
      status(savedInstitutions) shouldBe OK
      (contentAsJson(savedInstitutions) \ "ids")
        .as[List[String]] shouldBe List(f.otherBank.toString, f.bank.toString)
      val savedAccounts = route(
        app,
        post(
          routes.AccountsController.reorder(f.bank).url,
          f.cookie,
          Seq(f.current, f.savings),
        ).withCSRFToken,
      ).value
      status(savedAccounts) shouldBe OK
      val accountPage = get(routes.AccountsController.list().url, f.cookie)
      order(
        accountPage,
        ">A Bank</h2>",
        ">Other account</a></td>",
        ">Z Bank</h2>",
        ">Current</a></td>",
        ">Savings</a></td>",
      )
      val create = get(routes.AddSnapshotController.get().url, f.cookie)
      order(
        create,
        "<h2>A Bank</h2>",
        s"name=\"entries[0].accountId\" value=\"${f.otherAccount}\"",
        "Other account</label>",
        "<h2>Z Bank</h2>",
        s"name=\"entries[1].accountId\" value=\"${f.current}\"",
        s"name=\"entries[2].accountId\" value=\"${f.savings}\"",
      )
      val edit = get(routes.SnapshotController.edit(id).url, f.cookie)
      order(
        edit,
        "<h2>A Bank</h2>",
        "Other account</label>",
        "<h2>Z Bank</h2>",
        "Current</label>",
        "Savings</label>",
      )
      "<h2>Z Bank</h2>".r.findAllIn(create).size shouldBe 1
      "<h2>Z Bank</h2>".r.findAllIn(edit).size shouldBe 1
      edit should not include "Z Bank —"
      val original = snapshots.findById(id, f.user).execute.value
      accounts.archive(f.current, f.user).execute
      institutions.rename(f.bank, f.user)("Renamed bank").execute
      val detail = get(routes.SnapshotController.detail(id).url, f.cookie)
      order(detail, ">Other account</td>", ">Current</td>", ">Savings</td>")
      val stored = snapshots.findById(id, f.user).execute.value
      stored.snapshot shouldBe original.snapshot
      stored.entries.map(row => row.accountId -> row.balance).toMap shouldBe original.entries
        .map(row => row.accountId -> row.balance)
        .toMap
      accounts.unarchive(f.current, f.user).execute
      accounts.list(f.user).execute.map(_.account.id) shouldBe List(
        f.otherAccount,
        f.current,
        f.savings,
      )
    }

    "reject invalid sets and cross-institution moves without changing the order" in {
      val f        = setup()
      val foreign  = setup("foreign@example.com")
      val archived = accounts.insert(f.bank, f.user, "Archived", models.Category.LiquidCapital).execute.value
      accounts.archive(archived, f.user).execute
      for ids <- List(
          Seq(f.savings),
          Seq(f.current, f.current),
          Seq(f.current, f.otherAccount),
          Seq(f.current, foreign.savings),
          Seq(f.current, archived),
          Seq(f.current, 999999L),
        )
      do
        status(
          route(
            app,
            post(routes.AccountsController.reorder(f.bank).url, f.cookie, ids).withCSRFToken,
          ).value,
        ) shouldBe CONFLICT
      for ids <- List(Seq(f.bank), Seq(f.bank, f.bank), Seq(f.bank, foreign.bank)) do
        status(
          route(
            app,
            post(routes.InstitutionsController.reorder().url, f.cookie, ids).withCSRFToken,
          ).value,
        ) shouldBe CONFLICT
      val malformed = FakeRequest(POST, routes.InstitutionsController.reorder().url)
        .withCookies(f.cookie)
        .withFormUrlEncodedBody("ids[0]" -> "not-an-id")
        .withCSRFToken
      status(route(app, malformed).value) shouldBe BAD_REQUEST
      status(
        route(
          app,
          post(
            routes.AccountsController.reorder(foreign.bank).url,
            f.cookie,
            Seq(foreign.savings, foreign.current),
          ).withCSRFToken,
        ).value,
      ) shouldBe NOT_FOUND
      institutions.list(f.user).execute.map(_.id) shouldBe List(f.bank, f.otherBank)
      accounts.list(f.user).execute.map(_.account.id) shouldBe List(
        f.savings,
        f.current,
        f.otherAccount,
      )
      // A newly added account makes an already-open list stale.
      accounts.insert(f.bank, f.user, "New account", models.Category.LiquidCapital).execute.value
      status(
        route(
          app,
          post(
            routes.AccountsController.reorder(f.bank).url,
            f.cookie,
            Seq(f.current, f.savings),
          ).withCSRFToken,
        ).value,
      ) shouldBe CONFLICT
    }

    "require authentication and CSRF, including accepting a token rendered on the list" in {
      val f    = setup()
      val urls = List(
        routes.InstitutionsController.reorder().url,
        routes.AccountsController.reorder(f.bank).url,
      )
      for url <- urls do
        val anonymous = route(app, FakeRequest(POST, url).withCSRFToken).value
        status(anonymous) shouldBe SEE_OTHER
        redirectLocation(anonymous) shouldBe Some(routes.LogInController.get().url)
        val noToken = post(url, f.cookie, Seq(f.current, f.savings))
          .withHeaders("Cookie" -> s"${f.cookie.name}=${f.cookie.value}")
        status(route(app, noToken).value) shouldBe FORBIDDEN
      val opened = route(
        app,
        FakeRequest(GET, routes.AccountsController.list().url).withCookies(f.cookie),
      ).value
      val tokenInput = "<input\\b[^>]*>".r
        .findAllIn(contentAsString(opened))
        .find(_.contains("name=\"csrfToken\""))
        .value
      val token          = "value=\"([^\"]+)\"".r.findFirstMatchIn(tokenInput).value.group(1)
      val browserRequest =
        post(routes.AccountsController.reorder(f.bank).url, f.cookie, Seq(f.current, f.savings))
          .withFormUrlEncodedBody(
            "ids[0]"    -> f.current.toString,
            "ids[1]"    -> f.savings.toString,
            "csrfToken" -> token,
          )
          .withSession(session(opened).data.toSeq*)
          .withHeaders("Cookie" -> s"${f.cookie.name}=${f.cookie.value}")
      status(route(app, browserRequest).value) shouldBe OK
    }
  }
