package controllers

import basespecs.DbSpec
import forms.snapshots.{SnapshotEntryData, SnapshotFormData}
import implicits.Repository.*
import models.Category
import models.SnapshotCreationResult.Saved
import org.typelevel.doobie.implicits.*
import persistence.{AccountRepository, InstitutionRepository, SessionRepository, SnapshotRepository}
import play.api.mvc.Cookie
import play.api.test.CSRFTokenHelper.*
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import services.SnapshotService

import java.time.LocalDate

class CategoryReportingHttpSpec extends DbSpec:
  private lazy val accounts = inject[AccountRepository]
  private lazy val institutions = inject[InstitutionRepository]
  private lazy val snapshots = inject[SnapshotRepository]
  private lazy val sessions = inject[SessionRepository]
  private lazy val service = inject[SnapshotService]
  private val date = LocalDate.of(2026, 1, 10)

  private case class Owner(user: Long, bank: Long, cookie: Cookie)
  private def owner(email: String = "reporting@example.com"): Owner =
    val user = insertTestUser(email)
    val bank = institutions.insert("Bank", user).execute.value
    val session = sessions.insert(user, validSession.expiresAt).execute
    Owner(user, bank, Cookie("session-id", session.toString))

  private def save(user: Long, day: LocalDate, balances: (Long, Int)*): Long =
    val Saved(id) = snapshots.create(user, SnapshotFormData(day, None,
      balances.map((id, amount) => SnapshotEntryData(id, BigDecimal(amount))))).execute: @unchecked
    id

  private def get(url: String, cookie: Cookie): String =
    val result = route(app, FakeRequest(GET, url).withCookies(cookie)).value
    status(result) shouldBe OK
    contentAsString(result)

  private def metric(html: String, label: String): List[String] =
    val heading = s"<th scope=\"row\">$label</th>"
    html should include(heading)
    val cells = html.substring(html.indexOf(heading)).split("</tr>", 2).head
    "<td[^>]*>\\s*([^<]*?)\\s*</td>".r.findAllMatchIn(cells).map(_.group(1)).toList

  private case class History(owner: Owner, ids: List[Long], latest: Long, previous: Long)
  private def history(): History =
    val f = owner()
    val ids = Category.values.toList.map(category =>
      accounts.insert(f.bank, f.user, category.label, category).execute.value)
    // Create the latest first: creation order must not select the comparison.
    val latest = save(f.user, date, ids.zip(List(80, 220, 300, 450))*)
    val previous = save(f.user, date.minusDays(1), ids.zip(List(100, 200, 300, 400))*)
    save(f.user, date.minusDays(10), ids.zip(List(1, 2, 3, 4))*)
    accounts.archive(ids.last, f.user).execute
    History(f, ids, latest, previous)

  "Category reporting through HTTP" should {
    "show dated totals and signed changes including archived Pension balances" in {
      val h = history()
      val html = get(routes.HomeController.home().url, h.owner.cookie)
      html should include(s"href=\"${routes.SnapshotController.detail(h.latest).url}\">$date</a>")
      html should include(s"href=\"${routes.SnapshotController.detail(h.previous).url}\">2026-01-09</a>")
      val columns = "<th scope=\"col\"[^>]*>([^<]+)</th>".r.findAllMatchIn(html).map(_.group(1)).toList
      columns shouldBe List("Metric", "Liquid Capital", "Long-term Savings", "House Deposit", "Pension", "Overall")
      metric(html, "Balance") shouldBe List("£80.00", "£220.00", "£300.00", "£450.00", "£1,050.00")
      metric(html, "£ change") shouldBe List("−£20.00", "+£20.00", "£0.00", "+£50.00", "+£50.00")
      metric(html, "% change") shouldBe List("−20.00%", "+10.00%", "0.00%", "+12.50%", "+5.00%")
      val overview = service.overview(h.owner.user)
      overview.latest.value.snapshot.id shouldBe h.latest
      overview.previous.value.snapshot.id shouldBe h.previous
      overview.latest.value.categoryTotals.value.map(_._2).sum shouldBe BigDecimal(1050)
      overview.latest.value.categoryTotals.value.toMap.apply(Category.Pension) shouldBe BigDecimal(450)
      val historical = get(routes.SnapshotController.detail(h.previous).url, h.owner.cookie)
      historical should include("Total: £1,000.00")
      historical should include("<dt>Pension</dt><dd>£400.00</dd>")
      historical should include("<td>£400.00</td>")
      get(routes.SnapshotController.list().url, h.owner.cookie) should include(
        s"href=\"${routes.SnapshotController.detail(h.previous).url}\"")
    }

    "regroup both snapshots after combined editing without changing monetary history" in {
      val h = history()
      val beforeLatest = snapshots.findById(h.latest, h.owner.user).execute.value
      val beforePrevious = snapshots.findById(h.previous, h.owner.user).execute.value
      val result = route(app,
        FakeRequest(POST, routes.RenameAccountController.post(h.ids.head).url)
          .withCookies(h.owner.cookie)
          .withFormUrlEncodedBody("name" -> "Deposit account", "category" -> "HouseDeposit")
          .withCSRFToken).value
      status(result) shouldBe SEE_OTHER
      val latest = snapshots.findById(h.latest, h.owner.user).execute.value
      val previous = snapshots.findById(h.previous, h.owner.user).execute.value
      for (after, before) <- List(latest -> beforeLatest, previous -> beforePrevious) do
        after.snapshot shouldBe before.snapshot
        after.total shouldBe before.total
        after.entries.map(e => e.accountId -> e.balance) shouldBe before.entries.map(e => e.accountId -> e.balance)
      latest.categoryTotals.value.toMap.apply(Category.LiquidCapital) shouldBe BigDecimal(0)
      latest.categoryTotals.value.toMap.apply(Category.HouseDeposit) shouldBe BigDecimal(380)
      previous.categoryTotals.value.toMap.apply(Category.HouseDeposit) shouldBe BigDecimal(400)
      val html = get(routes.HomeController.home().url, h.owner.cookie)
      metric(html, "Balance") shouldBe List("£0.00", "£220.00", "£380.00", "£450.00", "£1,050.00")
      metric(html, "£ change") shouldBe List("£0.00", "+£20.00", "−£20.00", "+£50.00", "+£50.00")
      metric(html, "% change") shouldBe List("N/A", "+10.00%", "−5.00%", "+12.50%", "+5.00%")
      get(routes.SnapshotController.detail(h.previous).url, h.owner.cookie) should include(
        "<dt>House Deposit</dt><dd>£400.00</dd>")
    }

    "withhold affected category totals and comparisons until legacy accounts are explicitly classified" in {
      val f = owner()
      val known = accounts.insert(f.bank, f.user, "Known", Category.Pension).execute.value
      val legacy = sql"insert into accounts (institution_id, name, sort_order) values (${f.bank}, 'Legacy', 2) returning id"
        .query[Long].unique.execute
      val previous = save(f.user, date.minusDays(1), known -> 100, legacy -> 20)
      accounts.archive(legacy, f.user).execute
      val latest = save(f.user, date, known -> 150)
      val html = get(routes.HomeController.home().url, f.cookie)
      metric(html, "Balance") shouldBe List("£0.00", "£0.00", "£0.00", "£150.00", "£150.00")
      metric(html, "£ change") shouldBe List("N/A", "N/A", "N/A", "N/A", "+£30.00")
      metric(html, "% change") shouldBe List("N/A", "N/A", "N/A", "N/A", "+25.00%")
      html should include("Category changes are unavailable")
      html should include(s"href=\"${routes.RenameAccountController.get(legacy).url}\"")
      val historical = get(routes.SnapshotController.detail(previous).url, f.cookie)
      historical should include("Total: £120.00")
      historical should include("Category totals are incomplete")
      historical should not include "<dt>Pension</dt>"
      historical should include("<td>£20.00</td>")
      service.overview(f.user).latest.value.snapshot.id shouldBe latest
      val classified = route(app, FakeRequest(POST, routes.RenameAccountController.post(legacy).url)
        .withCookies(f.cookie).withFormUrlEncodedBody("name" -> "Legacy", "category" -> "LiquidCapital")
        .withCSRFToken).value
      status(classified) shouldBe SEE_OTHER
      val complete = get(routes.HomeController.home().url, f.cookie)
      complete should not include "Category changes are unavailable"
      metric(complete, "£ change").head shouldBe "−£20.00"
      get(routes.SnapshotController.detail(previous).url, f.cookie) should include(
        "<dt>Liquid Capital</dt><dd>£20.00</dd>")
    }

    "show first-snapshot and single-snapshot states without invented comparisons" in {
      val f = owner()
      val empty = get(routes.HomeController.home().url, f.cookie)
      empty should include("Record your first snapshot")
      empty should include(routes.AddSnapshotController.get().url)
      empty should not include "class=\"overview-table\""
      val account = accounts.insert(f.bank, f.user, "Cash", Category.LiquidCapital).execute.value
      val id = save(f.user, date, account -> -10)
      val single = get(routes.HomeController.home().url, f.cookie)
      metric(single, "Balance") shouldBe List("−£10.00", "£0.00", "£0.00", "£0.00", "−£10.00")
      single should not include ">£ change</th>"
      single should not include ">% change</th>"
      service.overview(f.user).previous shouldBe None
      sql"update accounts set category = null where id = $account".update.run.execute
      val unclassified = get(routes.HomeController.home().url, f.cookie)
      unclassified should include("Category totals are incomplete")
      metric(unclassified, "Balance") shouldBe List("N/A", "N/A", "N/A", "N/A", "−£10.00")
      get(routes.SnapshotController.detail(id).url, f.cookie) should include("Category totals are incomplete")
    }

    "isolate owners and reject cross-owner entries in overview and historical reads" in {
      val h = history()
      val other = owner("private-reporting@example.com")
      val privateAccount = accounts.insert(other.bank, other.user, "Private pension", Category.Pension).execute.value
      val privateSnapshot = save(other.user, date.plusDays(1), privateAccount -> 999999)
      // The schema permits this corruption; reads must still defend both ownership boundaries.
      sql"insert into snapshot_entries (snapshot_id, account_id, balance) values (${h.latest}, $privateAccount, 999999)"
        .update.run.execute
      val html = get(routes.HomeController.home().url, h.owner.cookie)
      metric(html, "Balance").last shouldBe "£1,050.00"
      html should not include "Private pension"
      html should not include "£999,999.00"
      val detail = get(routes.SnapshotController.detail(h.latest).url, h.owner.cookie)
      detail should include("Total: £1,050.00")
      detail should not include "Private pension"
      status(route(app, FakeRequest(GET, routes.SnapshotController.detail(privateSnapshot).url)
        .withCookies(h.owner.cookie)).value) shouldBe NOT_FOUND
      service.overview(other.user).latest.value.total shouldBe BigDecimal(999999)
    }
  }
