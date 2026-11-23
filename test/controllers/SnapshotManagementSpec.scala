package controllers

import basespecs.DbSpec
import forms.snapshots.{SnapshotEntryData, SnapshotFormData}
import implicits.Repository.*
import models.SnapshotCreationResult.Saved
import org.typelevel.doobie.implicits.*
import persistence.{AccountRepository, InstitutionRepository, SessionRepository, SnapshotRepository}
import play.api.mvc.Cookie
import play.api.test.CSRFTokenHelper.*
import play.api.test.FakeRequest
import play.api.test.Helpers.*

import java.time.{LocalDate, ZoneId}

class SnapshotManagementSpec extends DbSpec:
  private lazy val snapshots    = inject[SnapshotRepository]
  private lazy val accounts     = inject[AccountRepository]
  private lazy val institutions = inject[InstitutionRepository]
  private lazy val sessions     = inject[SessionRepository]
  private val date              = LocalDate.now(ZoneId.of("Europe/London")).minusDays(2)

  private case class Fixture(user: Long, cookie: Cookie, snapshot: Long, first: Long, second: Long)

  private def setup(): Fixture =
    val user      = insertTestUser()
    val session   = sessions.insert(user, validSession.expiresAt).execute
    val bank      = institutions.insert("Bank", user).execute.value
    val first     = accounts.insert(bank, user, "First", models.Category.LiquidCapital).execute.value
    val second    = accounts.insert(bank, user, "Second", models.Category.LiquidCapital).execute.value
    val Saved(id) = snapshots
      .create(
        user,
        SnapshotFormData(
          date,
          Some("Original notes"),
          Seq(
            SnapshotEntryData(first, BigDecimal("12.34")),
            SnapshotEntryData(second, BigDecimal("-2.00")),
          ),
        ),
      )
      .execute: @unchecked
    Fixture(user, Cookie("session-id", session.toString), id, first, second)

  private def editRequest(
    f: Fixture,
    selectedDate: String,
    first: String = "0",
    second: String = "-3.21",
    notes: String = "Changed notes",
  ) =
    FakeRequest(POST, routes.SnapshotController.save(f.snapshot).url)
      .withCookies(f.cookie)
      .withFormUrlEncodedBody(
        "date"                 -> selectedDate,
        "notes"                -> notes,
        "entries[0].accountId" -> f.first.toString,
        "entries[0].balance"   -> first,
        "entries[1].accountId" -> f.second.toString,
        "entries[1].balance"   -> second,
      )

  private def get(url: String, cookie: Cookie) =
    route(app, FakeRequest(GET, url).withCookies(cookie)).value

  private def headings(html: String): List[String] =
    "<h2>([^<]+)</h2>".r.findAllMatchIn(html).map(_.group(1)).toList

  "Snapshot management through HTTP" should {
    "link dates to owned details and include archived history and saved edit values" in {
      val f    = setup()
      val bank = accounts.findById(f.first, f.user).execute.value.institutionId
      accounts.archive(f.first, f.user).execute
      accounts.archive(f.second, f.user).execute
      institutions.archive(bank, f.user).execute
      val list = contentAsString(get(routes.SnapshotController.list().url, f.cookie))
      list should include(s"href=\"${routes.SnapshotController.detail(f.snapshot).url}\">$date</a>")
      val detail = get(routes.SnapshotController.detail(f.snapshot).url, f.cookie)
      status(detail) shouldBe OK
      val html = contentAsString(detail)
      Seq(
        "Bank",
        "First",
        "Second",
        "<td>£12.34</td>",
        "<td>−£2.00</td>",
        "<p>Total: £10.34</p>",
        "Original notes",
      ).foreach(
        html should include(_),
      )
      html should include(s"href=\"${routes.SnapshotController.edit(f.snapshot).url}\"")
      html should include(s"href=\"${routes.SnapshotController.confirmDelete(f.snapshot).url}\"")
      val edit = contentAsString(get(routes.SnapshotController.edit(f.snapshot).url, f.cookie))
      Seq(date.toString, "Original notes", "12.34", "-2.00").foreach(value =>
        edit should include(s"value=\"$value\""),
      )
      edit should not include "Load balances"
      headings(edit) shouldBe List("Bank")
      edit should include("First</label>")
      edit should include("Second</label>")
      edit should not include "Bank —"
      val saved = route(app, editRequest(f, date.minusDays(1).toString).withCSRFToken).value
      status(saved) shouldBe SEE_OTHER
      redirectLocation(saved) shouldBe Some(routes.SnapshotController.detail(f.snapshot).url)
      val stored = snapshots.findById(f.snapshot, f.user).execute.value
      stored.snapshot.date shouldBe date.minusDays(1)
      stored.snapshot.notes shouldBe Some("Changed notes")
      stored.entries.map(_.accountId) shouldBe List(f.first, f.second)
      stored.entries.map(_.balance) shouldBe List(BigDecimal(0), BigDecimal("-3.21"))
      val updatedList = contentAsString(get(routes.SnapshotController.list().url, f.cookie))
      updatedList should include(date.minusDays(1).toString)
      updatedList should include("<td>−£3.21</td>")
    }

    "group edit fields by institution while preserving indexes, repeated names and invalid raw values" in {
      val f          = setup()
      val otherBank  = institutions.insert("Other bank", f.user).execute.value
      val otherFirst = accounts.insert(otherBank, f.user, "First", models.Category.LiquidCapital).execute.value
      val Saved(id)  = snapshots
        .create(
          f.user,
          SnapshotFormData(
            date.minusDays(1),
            Some("Grouped notes"),
            Seq(
              SnapshotEntryData(f.first, BigDecimal("12.34")),
              SnapshotEntryData(f.second, BigDecimal("-2.00")),
              SnapshotEntryData(otherFirst, BigDecimal("56.78")),
            ),
          ),
        )
        .execute: @unchecked
      accounts.archive(f.second, f.user).execute
      val before = snapshots.findById(id, f.user).execute.value
      val edit   = contentAsString(get(routes.SnapshotController.edit(id).url, f.cookie))
      headings(edit) shouldBe List("Bank", "Other bank")
      "First</label>".r.findAllIn(edit).size shouldBe 2
      edit should include("Second</label>")
      edit should not include "Bank —"
      edit.indexOf("name=\"notes\"") should be < edit.indexOf("<h2>Bank</h2>")
      edit.indexOf("<h2>Bank</h2>") should be < edit.indexOf("name=\"entries[0].balance\"")
      edit.indexOf("name=\"entries[1].balance\"") should be < edit.indexOf("<h2>Other bank</h2>")
      edit.indexOf("<h2>Other bank</h2>") should be < edit.indexOf("name=\"entries[2].balance\"")
      for (accountId, index) <- List(f.first, f.second, otherFirst).zipWithIndex do
        edit should include(s"name=\"entries[$index].accountId\" value=\"$accountId\"")
      val invalid = FakeRequest(POST, routes.SnapshotController.save(id).url)
        .withCookies(f.cookie)
        .withFormUrlEncodedBody(
          "date"                 -> date.minusDays(1).toString,
          "notes"                -> "Raw notes",
          "entries[0].accountId" -> f.first.toString,
          "entries[0].balance"   -> "bad-first",
          "entries[1].accountId" -> f.second.toString,
          "entries[1].balance"   -> "8.76",
          "entries[2].accountId" -> otherFirst.toString,
          "entries[2].balance"   -> "98.76",
        )
        .withCSRFToken
      val response = route(app, invalid).value
      status(response) shouldBe BAD_REQUEST
      val html = contentAsString(response)
      headings(html) shouldBe List("Bank", "Other bank")
      html should include("value=\"bad-first\"")
      html should include("id=\"entries_1_balance\" name=\"entries[1].balance\" value=\"8.76\"")
      html should include("id=\"entries_2_balance\" name=\"entries[2].balance\" value=\"98.76\"")
      html should include("value=\"Raw notes\"")
      snapshots.findById(id, f.user).execute.value shouldBe before
    }

    "format large displayed amounts while keeping creation and editing inputs plain" in {
      val f = setup()
      status(
        route(app, editRequest(f, date.toString, "12345.67", "-2345.67").withCSRFToken).value,
      ) shouldBe SEE_OTHER
      val detail = contentAsString(get(routes.SnapshotController.detail(f.snapshot).url, f.cookie))
      detail should include("<td>£12,345.67</td>")
      detail should include("<td>−£2,345.67</td>")
      detail should include("<p>Total: £10,000.00</p>")
      contentAsString(get(routes.SnapshotController.list().url, f.cookie)) should include(
        "<td>£10,000.00</td>",
      )
      contentAsString(
        get(routes.SnapshotController.confirmDelete(f.snapshot).url, f.cookie),
      ) should include("<p>Total: £10,000.00</p>")
      val edit = contentAsString(get(routes.SnapshotController.edit(f.snapshot).url, f.cookie))
      edit should include("value=\"12345.67\"")
      edit should include("value=\"-2345.67\"")
      val create = contentAsString(get(routes.AddSnapshotController.get().url, f.cookie))
      create should include("value=\"12345.67\"")
      create should include("value=\"-2345.67\"")
    }

    "preserve raw amounts and their errors by account when the saved order changes" in {
      val f           = setup()
      val institution = accounts.findById(f.first, f.user).execute.value.institutionId
      accounts.reorder(institution, f.user, Seq(f.second, f.first)).execute shouldBe
        models.ReorderResult.Saved(List(f.second, f.first))
      val result =
        route(app, editRequest(f, date.toString, "bad-first", "8.76").withCSRFToken).value
      status(result) shouldBe BAD_REQUEST
      val html = contentAsString(result)
      headings(html) shouldBe List("Bank")
      html.indexOf("Second</label>") should be < html.indexOf("First</label>")
      html should include(s"name=\"entries[0].accountId\" value=\"${f.second}\"")
      html should include(s"name=\"entries[1].accountId\" value=\"${f.first}\"")
      html should include("id=\"entries_0_balance\" name=\"entries[0].balance\" value=\"8.76\"")
      html should include(
        "id=\"entries_1_balance\" name=\"entries[1].balance\" value=\"bad-first\"",
      )
      snapshots.findById(f.snapshot, f.user).execute.value.entries.map(_.balance) shouldBe
        List(BigDecimal("-2.00"), BigDecimal("12.34"))
    }

    "accept CSRF tokens rendered by the edit and confirmation forms" in {
      val f = setup()
      def browserRequest(
        url: String,
        request: play.api.test.FakeRequest[play.api.mvc.AnyContentAsFormUrlEncoded],
      ) =
        val opened = get(url, f.cookie)
        status(opened) shouldBe OK
        val token = "<input\\b[^>]*>".r
          .findAllIn(contentAsString(opened))
          .find(_.contains("name=\"csrfToken\""))
          .value
        val value = "value=\"([^\"]+)\"".r.findFirstMatchIn(token).value.group(1)
        request
          .withSession(session(opened).data.toSeq*)
          .withHeaders("Cookie" -> s"${f.cookie.name}=${f.cookie.value}", "Csrf-Token" -> value)
      val edited = route(
        app,
        browserRequest(
          routes.SnapshotController.edit(f.snapshot).url,
          editRequest(f, date.toString),
        ),
      ).value
      status(edited) shouldBe SEE_OTHER
      val deleted = route(
        app,
        browserRequest(
          routes.SnapshotController.confirmDelete(f.snapshot).url,
          FakeRequest(POST, routes.SnapshotController.delete(f.snapshot).url)
            .withCookies(f.cookie)
            .withFormUrlEncodedBody(),
        ),
      ).value
      status(deleted) shouldBe SEE_OTHER
      snapshots.findById(f.snapshot, f.user).execute shouldBe None
    }

    "allow the original date, clear notes and accept the supported amount boundaries" in {
      val f      = setup()
      val result = route(
        app,
        editRequest(f, date.toString, "999999999999.99", "-999999999999.99", "").withCSRFToken,
      ).value
      status(result) shouldBe SEE_OTHER
      val stored = snapshots.findById(f.snapshot, f.user).execute.value
      stored.snapshot.notes shouldBe None
      stored.total shouldBe BigDecimal(0)
    }

    "reject invalid edits and preserve submitted values without changing saved data" in {
      val f        = setup()
      val original = snapshots.findById(f.snapshot, f.user).execute.value
      val cases    = List(
        ("not-a-date", "1", "Enter a valid date"),
        (
          LocalDate.now(ZoneId.of("Europe/London")).plusDays(1).toString,
          "1",
          "Date must be today or earlier",
        ),
        (date.toString, "not-an-amount", ""),
        (date.toString, "1.234", "Use at most two decimal places"),
        (date.toString, "1000000000000", "Balance is outside the supported range"),
        (date.toString, "-1000000000000", "Balance is outside the supported range"),
      )
      for (selectedDate, balance, message) <- cases do
        val result = route(app, editRequest(f, selectedDate, balance).withCSRFToken).value
        status(result) shouldBe BAD_REQUEST
        val html = contentAsString(result)
        html should include(s"value=\"$balance\"")
        html should include("value=\"Changed notes\"")
        if message.nonEmpty then html should include(message)
        snapshots.findById(f.snapshot, f.user).execute.value shouldBe original
    }

    "reject another snapshot's date without changing either snapshot or the list order" in {
      val f              = setup()
      val Saved(otherId) = snapshots
        .create(
          f.user,
          SnapshotFormData(
            date.plusDays(1),
            None,
            Seq(
              SnapshotEntryData(f.first, BigDecimal(5)),
              SnapshotEntryData(f.second, BigDecimal(6)),
            ),
          ),
        )
        .execute: @unchecked
      val original = snapshots.findById(f.snapshot, f.user).execute.value
      val other    = snapshots.findById(otherId, f.user).execute.value
      val result   =
        route(app, editRequest(f, date.plusDays(1).toString, "99.99").withCSRFToken).value
      status(result) shouldBe BAD_REQUEST
      contentAsString(result) should include("A snapshot already exists for this date.")
      contentAsString(result) should include("value=\"99.99\"")
      snapshots.findById(f.snapshot, f.user).execute.value shouldBe original
      snapshots.findById(otherId, f.user).execute.value shouldBe other
      val list = contentAsString(get(routes.SnapshotController.list().url, f.cookie))
      list.indexOf(s">${date.plusDays(1)}</a>") should be < list.indexOf(s">$date</a>")
    }

    "require confirmation and delete only the selected snapshot and its entries" in {
      val f              = setup()
      val Saved(otherId) = snapshots
        .create(
          f.user,
          SnapshotFormData(
            date.plusDays(1),
            None,
            Seq(
              SnapshotEntryData(f.first, BigDecimal(5)),
              SnapshotEntryData(f.second, BigDecimal(6)),
            ),
          ),
        )
        .execute: @unchecked
      val confirmation = get(routes.SnapshotController.confirmDelete(f.snapshot).url, f.cookie)
      status(confirmation) shouldBe OK
      val html = contentAsString(confirmation)
      html should include(date.toString)
      html should include("<p>Total: £10.34</p>")
      html should include("cannot be undone")
      html should include(
        s"href=\"${routes.SnapshotController.detail(f.snapshot).url}\">Cancel</a>",
      )
      status(get(routes.SnapshotController.detail(f.snapshot).url, f.cookie)) shouldBe OK
      snapshots.findById(f.snapshot, f.user).execute should not be empty
      val result = route(
        app,
        FakeRequest(POST, routes.SnapshotController.delete(f.snapshot).url)
          .withCookies(f.cookie)
          .withCSRFToken,
      ).value
      status(result) shouldBe SEE_OTHER
      redirectLocation(result) shouldBe Some(routes.SnapshotController.list().url)
      snapshots.findById(f.snapshot, f.user).execute shouldBe None
      sql"select count(*) from snapshot_entries where snapshot_id = ${f.snapshot}"
        .query[Long]
        .unique
        .execute shouldBe 0L
      snapshots.findById(otherId, f.user).execute.value.total shouldBe BigDecimal(11)
      status(get(routes.SnapshotController.detail(f.snapshot).url, f.cookie)) shouldBe NOT_FOUND
      contentAsString(
        get(routes.SnapshotController.list().url, f.cookie),
      ) should not include s">$date</a>"
    }

    "refresh ordering after edits and fall back from a deleted last page" in {
      val f = setup()
      for i <- 1 to 20 do
        snapshots
          .create(
            f.user,
            SnapshotFormData(
              date.minusDays(i.toLong),
              None,
              Seq(
                SnapshotEntryData(f.first, BigDecimal(i)),
                SnapshotEntryData(f.second, BigDecimal(0)),
              ),
            ),
          )
          .execute shouldBe a[Saved]
      val movedDate = date.minusDays(30)
      status(route(app, editRequest(f, movedDate.toString).withCSRFToken).value) shouldBe SEE_OTHER
      val lastPage = contentAsString(get(routes.SnapshotController.list(Some("2")).url, f.cookie))
      lastPage should include(s">$movedDate</a>")
      status(
        route(
          app,
          FakeRequest(POST, routes.SnapshotController.delete(f.snapshot).url)
            .withCookies(f.cookie)
            .withCSRFToken,
        ).value,
      ) shouldBe SEE_OTHER
      val fallback = contentAsString(get(routes.SnapshotController.list(Some("2")).url, f.cookie))
      fallback shouldBe contentAsString(get(routes.SnapshotController.list().url, f.cookie))
      fallback should not include s">$movedDate</a>"
      fallback should not include "Snapshot pages"
    }

    "protect all snapshot endpoints from unauthenticated and cross-user access" in {
      val f             = setup()
      val other         = insertTestUser("other@example.com")
      val session       = sessions.insert(other, validSession.expiresAt).execute
      val foreignCookie = Cookie("session-id", session.toString)
      val paths         = List(
        GET  -> routes.SnapshotController.detail(f.snapshot).url,
        GET  -> routes.SnapshotController.edit(f.snapshot).url,
        POST -> routes.SnapshotController.save(f.snapshot).url,
        GET  -> routes.SnapshotController.confirmDelete(f.snapshot).url,
        POST -> routes.SnapshotController.delete(f.snapshot).url,
      )
      for (method, url) <- paths do
        val anonymous = route(app, FakeRequest(method, url).withCSRFToken).value
        status(anonymous) shouldBe SEE_OTHER
        redirectLocation(anonymous) shouldBe Some(routes.LogInController.get().url)
        val foreign =
          route(app, FakeRequest(method, url).withCookies(foreignCookie).withCSRFToken).value
        status(foreign) shouldBe NOT_FOUND
        val missingUrl = url.replace(s"/${f.snapshot}", "/999999")
        status(
          route(app, FakeRequest(method, missingUrl).withCookies(f.cookie).withCSRFToken).value,
        ) shouldBe NOT_FOUND
      snapshots.findById(f.snapshot, f.user).execute.value.total shouldBe BigDecimal("10.34")
    }

    "reject edit and delete requests without CSRF even with an authenticated session" in {
      val f        = setup()
      val original = snapshots.findById(f.snapshot, f.user).execute.value
      val requests = List(
        editRequest(f, date.toString),
        FakeRequest(POST, routes.SnapshotController.delete(f.snapshot).url)
          .withCookies(f.cookie)
          .withFormUrlEncodedBody(),
      )
      for request <- requests do
        val result =
          route(app, request.withHeaders("Cookie" -> s"${f.cookie.name}=${f.cookie.value}")).value
        status(result) shouldBe FORBIDDEN
      snapshots.findById(f.snapshot, f.user).execute.value shouldBe original
    }
  }
