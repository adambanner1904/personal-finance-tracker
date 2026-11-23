package controllers

import basespecs.DbSpec
import implicits.Repository.*
import models.Category
import org.typelevel.doobie.implicits.*
import persistence.{AccountRepository, InstitutionRepository, SessionRepository}
import play.api.mvc.Cookie
import play.api.test.CSRFTokenHelper.*
import play.api.test.FakeRequest
import play.api.test.Helpers.*

class AccountCategoryManagementSpec extends DbSpec:
  private lazy val accounts = inject[AccountRepository]
  private lazy val institutions = inject[InstitutionRepository]
  private lazy val sessions = inject[SessionRepository]

  private case class Owner(user: Long, bank: Long, cookie: Cookie)
  private def owner(email: String = "categories@example.com"): Owner =
    val user = insertTestUser(email)
    val bank = institutions.insert("Bank", user).execute.value
    val session = sessions.insert(user, validSession.expiresAt).execute
    Owner(user, bank, Cookie("session-id", session.toString))

  private def get(url: String, cookie: Cookie) =
    route(app, FakeRequest(GET, url).withCookies(cookie)).value

  private def post(url: String, cookie: Cookie, fields: (String, String)*) =
    route(app, FakeRequest(POST, url).withCookies(cookie)
      .withFormUrlEncodedBody(fields*).withCSRFToken).value

  "Detail-first account and institution management" should {
    "link list names to details and edit account name and category together" in {
      val f = owner()
      for category <- Category.values do
        val created = post(routes.AddAccountController.post().url, f.cookie,
          "institutionId" -> f.bank.toString, "name" -> category.label, "category" -> category.key)
        status(created) shouldBe SEE_OTHER
      val rows = accounts.list(f.user).execute
      rows.map(_.account.category) shouldBe Category.values.toList.map(Some(_))
      val account = rows.head.account
      val list = contentAsString(get(routes.AccountsController.list().url, f.cookie))
      list should include(s"href=\"${routes.AccountsController.detail(account.id).url}\">${account.name}</a>")
      list should not include ">Edit</a>"
      list should not include ">Archive</a>"
      val institutionList = contentAsString(get(routes.InstitutionsController.list().url, f.cookie))
      institutionList should include(s"href=\"${routes.InstitutionsController.detail(f.bank).url}\">Bank</a>")
      institutionList should not include ">Archive</a>"
      institutionList should not include ">Rename</a>"
      val detail = get(routes.AccountsController.detail(account.id).url, f.cookie)
      status(detail) shouldBe OK
      contentAsString(detail) should include(s"href=\"${routes.RenameAccountController.get(account.id).url}\">Edit</a>")
      contentAsString(detail) should include(">Archive</a>")
      val edit = contentAsString(get(routes.RenameAccountController.get(account.id).url, f.cookie))
      edit should include("Edit Account")
      edit should include(s"value=\"${account.name}\"")
      edit should include("selected=\"selected\"")
      edit should include(s"href=\"${routes.AccountsController.detail(account.id).url}\">Cancel</a>")
      val saved = post(routes.RenameAccountController.post(account.id).url, f.cookie,
        "name" -> "Renamed", "category" -> "Pension")
      status(saved) shouldBe SEE_OTHER
      redirectLocation(saved) shouldBe Some(routes.AccountsController.detail(account.id).url)
      val stored = accounts.findById(account.id, f.user).execute.value
      stored.name shouldBe "Renamed"
      stored.category shouldBe Some(Category.Pension)
      val updated = contentAsString(get(redirectLocation(saved).value, f.cookie))
      updated should include("Renamed")
      updated should include("Pension")

      val institutionDetail = contentAsString(get(routes.InstitutionsController.detail(f.bank).url, f.cookie))
      institutionDetail should include(s"href=\"${routes.RenameInstitutionController.get(f.bank).url}\">Edit</a>")
      val institutionEdit = contentAsString(get(routes.RenameInstitutionController.get(f.bank).url, f.cookie))
      institutionEdit should include("value=\"Bank\"")
      institutionEdit should include(s"href=\"${routes.InstitutionsController.detail(f.bank).url}\">Cancel</a>")
      val renamed = post(routes.RenameInstitutionController.post(f.bank).url, f.cookie, "name" -> "New bank")
      status(renamed) shouldBe SEE_OTHER
      redirectLocation(renamed) shouldBe Some(routes.InstitutionsController.detail(f.bank).url)
      contentAsString(get(redirectLocation(renamed).value, f.cookie)) should include("New bank")
    }

    "reject invalid input without partial edits or invented classifications" in {
      val f = owner()
      val account = accounts.insert(f.bank, f.user, "Original", Category.HouseDeposit).execute.value
      for category <- List("", "Unsupported") do
        val invalid = post(routes.RenameAccountController.post(account).url, f.cookie,
          "name" -> "Unsaved name", "category" -> category)
        status(invalid) shouldBe BAD_REQUEST
        contentAsString(invalid) should include("Unsaved name")
        accounts.findById(account, f.user).execute.value.name shouldBe "Original"
        accounts.findById(account, f.user).execute.value.category shouldBe Some(Category.HouseDeposit)
        val invalidCreate = post(routes.AddAccountController.post().url, f.cookie,
          "institutionId" -> f.bank.toString, "name" -> "Unsaved creation", "category" -> category)
        status(invalidCreate) shouldBe BAD_REQUEST
      status(post(routes.RenameAccountController.post(account).url, f.cookie,
        "name" -> "", "category" -> "Pension")) shouldBe BAD_REQUEST
      accounts.findById(account, f.user).execute.value.category shouldBe Some(Category.HouseDeposit)
      accounts.list(f.user).execute.size shouldBe 1
      status(post(routes.RenameInstitutionController.post(f.bank).url, f.cookie, "name" -> "")) shouldBe BAD_REQUEST
      institutions.findById(f.bank, f.user).execute.value.name shouldBe "Bank"
    }

    "keep legacy and archived records viewable and editable without restoring them" in {
      val f = owner()
      val legacy = sql"""
        insert into accounts (institution_id, name, sort_order) values (${f.bank}, 'Legacy', 1) returning id
      """.query[Long].unique.execute
      accounts.findById(legacy, f.user).execute.value.category shouldBe None
      contentAsString(get(routes.AccountsController.detail(legacy).url, f.cookie)) should include("Not classified")
      val unclassifiedEdit = contentAsString(get(routes.RenameAccountController.get(legacy).url, f.cookie))
      for category <- Category.values do
        unclassifiedEdit should not include s"value=\"${category.key}\" selected"
      accounts.archive(legacy, f.user).execute
      institutions.archive(f.bank, f.user).execute
      val archivedList = contentAsString(get(routes.AccountsController.archived().url, f.cookie))
      archivedList should include(s"href=\"${routes.AccountsController.detail(legacy).url}\">Legacy</a>")
      archivedList should not include ">Unarchive</a>"
      val detail = contentAsString(get(routes.AccountsController.detail(legacy).url, f.cookie))
      detail should include(">Unarchive</a>")
      detail should not include ">Archive</a>"
      status(post(routes.RenameAccountController.post(legacy).url, f.cookie,
        "name" -> "Classified legacy", "category" -> "LongTermSavings")) shouldBe SEE_OTHER
      val stored = accounts.findById(legacy, f.user).execute.value
      stored.category shouldBe Some(Category.LongTermSavings)
      stored.archivedAt shouldBe defined
      contentAsString(get(routes.InstitutionsController.archived().url, f.cookie)) should include(
        s"href=\"${routes.InstitutionsController.detail(f.bank).url}\">Bank</a>")
      contentAsString(get(routes.InstitutionsController.detail(f.bank).url, f.cookie)) should include(">Unarchive</a>")
      status(post(routes.RenameInstitutionController.post(f.bank).url, f.cookie, "name" -> "Archived bank")) shouldBe SEE_OTHER
      institutions.findById(f.bank, f.user).execute.value.archivedAt shouldBe defined
    }

    "protect detail and edit pages with ownership, authentication and CSRF" in {
      val f = owner()
      val other = owner("other-categories@example.com")
      val foreign = accounts.insert(other.bank, other.user, "Private account", Category.Pension).execute.value
      val paths = List(
        routes.AccountsController.detail(foreign).url,
        routes.RenameAccountController.get(foreign).url,
        routes.InstitutionsController.detail(other.bank).url,
        routes.RenameInstitutionController.get(other.bank).url,
        routes.AccountsController.detail(999999L).url,
        routes.InstitutionsController.detail(999999L).url,
      )
      for path <- paths do
        status(get(path, f.cookie)) shouldBe NOT_FOUND
        status(route(app, FakeRequest(GET, path)).value) shouldBe SEE_OTHER
      status(post(routes.RenameAccountController.post(foreign).url, f.cookie,
        "name" -> "Stolen", "category" -> "LiquidCapital")) shouldBe NOT_FOUND
      status(post(routes.RenameInstitutionController.post(other.bank).url, f.cookie,
        "name" -> "Stolen")) shouldBe NOT_FOUND
      accounts.findById(foreign, other.user).execute.value.category shouldBe Some(Category.Pension)
      val request = FakeRequest(POST, routes.RenameAccountController.post(foreign).url)
        .withCookies(other.cookie)
        .withHeaders("Cookie" -> s"${other.cookie.name}=${other.cookie.value}")
        .withFormUrlEncodedBody("name" -> "CSRF attempt", "category" -> "LiquidCapital")
      status(route(app, request).value) shouldBe FORBIDDEN
      accounts.findById(foreign, other.user).execute.value.name shouldBe "Private account"
    }
  }
