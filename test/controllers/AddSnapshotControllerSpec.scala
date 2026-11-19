package controllers

import basespecs.ControllerSpec
import mocks.{MockAccountService, MockSnapshotService}
import forms.snapshots.{SnapshotEntryData, SnapshotFormData}
import models.SnapshotCreationResult
import models.AccountWithLatestBalance
import play.api.test.Helpers.*
import play.api.test.FakeRequest
import play.api.test.CSRFTokenHelper.*
import testdata.FakeAccounts
import java.time.{LocalDate, ZoneId}
import org.mockito.Mockito.{clearInvocations, verifyNoInteractions}

class AddSnapshotControllerSpec
    extends ControllerSpec
    with MockAccountService
    with MockSnapshotService
    with FakeAccounts:
  val controller =
    new AddSnapshotController(fakeUserAction, mockAccountService, mockSnapshotService, mcc)
  private val date           = LocalDate.of(2026, 5, 10)
  private val withoutHistory = currentAccount.copy(id = 3L, name = "No history")
  private val accounts       = List(
    AccountWithLatestBalance(currentAccount, "Halifax", Some(BigDecimal("123.45"))),
    AccountWithLatestBalance(withoutHistory, "Starling", None),
  )

  private def input(html: String, name: String): String =
    "<input\\b[^>]*>".r.findAllIn(html).find(_.contains(s"name=\"$name\"")).value

  private def headings(html: String): List[String] =
    "<h2>([^<]+)</h2>".r.findAllMatchIn(html).map(_.group(1)).toList

  private def submitted(date: String, balance: String) = fakeUserRequest(
    validSession,
    routes.AddSnapshotController.load().url,
    Some(
      Map(
        "date"                 -> date,
        "notes"                -> "Keep these notes",
        "entries[0].accountId" -> currentAccount.id.toString,
        "entries[0].balance"   -> balance,
        "entries[1].accountId" -> withoutHistory.id.toString,
        "entries[1].balance"   -> "987.65",
      ),
    ),
  )

  "AddSnapshotController" should {
    "initially load London's today and render labelled, indexed editable amounts, blanks, CSRF, and enabled saving" in {
      val today = LocalDate.now(ZoneId.of("Europe/London"))
      mockListAccountsWithLatestBalanceBefore(validUserId, today, accounts*)

      val result = controller.get().apply(userRequest)
      status(result) shouldBe OK
      val html = contentAsString(result)
      input(html, "date") should include(s"value=\"$today\"")
      input(html, "entries[0].accountId") should include(s"value=\"${currentAccount.id}\"")
      input(html, "entries[0].balance") should include("value=\"123.45\"")
      input(html, "entries[1].balance") should include("value=\"\"")
      input(html, "entries[1].balance") should not include "disabled"
      headings(html) shouldBe List("Halifax", "Starling")
      html should include("Current Account</label>")
      html should include("No history</label>")
      html should not include "Halifax —"
      html should not include "Starling —"
      val balanceId =
        "id=\"([^\"]+)\"".r.findFirstMatchIn(input(html, "entries[0].balance")).value.group(1)
      html should include(s"for=\"$balanceId\"")
      input(html, "csrfToken") should not be empty
      html should include(s"action=\"${routes.AddSnapshotController.post().url}\"")
      html should include(s"formaction=\"${routes.AddSnapshotController.load().url}\"")
      html should include("method=\"POST\"")
      html should include("Load balances for this date")
      html should include("<button type=\"submit\">Create Snapshot</button>")
      html should not include "Saving is not implemented"
      html should not include "onchange"
      html.substring(html.indexOf("<form"), html.indexOf("</form>")) should not include "<script"
    }

    "group multiple fields under one heading without resetting indexes or confusing repeated account names" in {
      val savings      = currentAccount.copy(id = 20L, name = "Savings")
      val otherCurrent = currentAccount.copy(id = 21L, institutionId = 99L)
      mockListAccountsWithLatestBalanceBefore(
        validUserId,
        date,
        AccountWithLatestBalance(currentAccount, "Halifax", Some(BigDecimal("12.34"))),
        AccountWithLatestBalance(savings, "Halifax", Some(BigDecimal("56.78"))),
        AccountWithLatestBalance(otherCurrent, "Starling", Some(BigDecimal("90.12"))),
      )
      val result = controller.load().apply(submitted(date.toString, "bad"))
      status(result) shouldBe OK
      val html = contentAsString(result)
      headings(html) shouldBe List("Halifax", "Starling")
      html.indexOf(input(html, "notes")) should be < html.indexOf("<h2>Halifax</h2>")
      html.indexOf("<h2>Halifax</h2>") should be < html.indexOf(input(html, "entries[0].balance"))
      html.indexOf(input(html, "entries[1].balance")) should be < html.indexOf("<h2>Starling</h2>")
      html.indexOf("<h2>Starling</h2>") should be < html.indexOf(input(html, "entries[2].balance"))
      for ((id, value), index) <- List(
          currentAccount.id -> "12.34",
          savings.id        -> "56.78",
          otherCurrent.id   -> "90.12",
        ).zipWithIndex
      do
        input(html, s"entries[$index].accountId") should include(s"value=\"$id\"")
        input(html, s"entries[$index].balance") should include(s"value=\"$value\"")
      "Current Account</label>".r.findAllIn(html).size shouldBe 2
      html should include("Savings</label>")
      html should not include "Halifax —"
      html should not include "Starling —"
    }

    "explicitly replace old amounts, including invalid numbers, while preserving notes" in {
      for oldBalance <- List("999.99", "not-a-number") do
        mockListAccountsWithLatestBalanceBefore(validUserId, date, accounts*)
        val result = controller.load().apply(submitted(date.toString, oldBalance))

        status(result) shouldBe OK
        val html = contentAsString(result)
        input(html, "date") should include(s"value=\"$date\"")
        input(html, "notes") should include("value=\"Keep these notes\"")
        input(html, "entries[0].balance") should include("value=\"123.45\"")
        input(html, "entries[1].balance") should include("value=\"\"")
        headings(html) shouldBe List("Halifax", "Starling")
        html should not include "not-a-number"
    }

    "preserve submitted dates, notes and raw amounts when the load date is invalid" in {
      mockListAccounts(
        validUserId,
        currentAccountWithInstitution,
        models.AccountWithInstitution(withoutHistory, "Starling"),
      )
      for invalidDate <- List("not-a-date", "2026-13-40", "") do
        val result = controller.load().apply(submitted(invalidDate, "not-a-number"))

        status(result) shouldBe BAD_REQUEST
        val html = contentAsString(result)
        input(html, "date") should include(s"value=\"$invalidDate\"")
        val expectedType = if invalidDate.isEmpty then "date" else "text"
        input(html, "date") should include(s"type=\"$expectedType\"")
        input(html, "notes") should include("value=\"Keep these notes\"")
        input(html, "entries[0].balance") should include("value=\"not-a-number\"")
        input(html, "entries[1].balance") should include("value=\"987.65\"")
        headings(html) shouldBe List("Halifax", "Starling")
        html should include("class=\"error\"")
    }

    "preserve each account's raw amount by ID when invalid-date recovery reverses account order" in {
      mockListAccounts(
        validUserId,
        models.AccountWithInstitution(withoutHistory, "Starling"),
        currentAccountWithInstitution,
      )

      val result = controller.load().apply(submitted("not-a-date", "123.4500"))

      status(result) shouldBe BAD_REQUEST
      val html = contentAsString(result)
      input(html, "date") should include("value=\"not-a-date\"")
      input(html, "notes") should include("value=\"Keep these notes\"")
      input(html, "entries[0].accountId") should include(s"value=\"${withoutHistory.id}\"")
      input(html, "entries[0].balance") should include("value=\"987.65\"")
      input(html, "entries[1].accountId") should include(s"value=\"${currentAccount.id}\"")
      input(html, "entries[1].balance") should include("value=\"123.4500\"")
      headings(html) shouldBe List("Starling", "Halifax")
      html should include("No history</label>")
      html should include("Current Account</label>")
      html should include("class=\"error\"")
    }

    "ignore submitted account IDs that are not in the user's eligible account list on invalid-date recovery" in {
      mockListAccounts(validUserId, currentAccountWithInstitution)
      val request = fakeUserRequest(
        validSession,
        routes.AddSnapshotController.load().url,
        Some(
          Map(
            "date"                 -> "not-a-date",
            "notes"                -> "Keep these notes",
            "entries[0].accountId" -> "999",
            "entries[0].balance"   -> "foreign amount",
            "entries[1].accountId" -> currentAccount.id.toString,
            "entries[1].balance"   -> "owned amount",
          ),
        ),
      )

      val result = controller.load().apply(request)

      status(result) shouldBe BAD_REQUEST
      val html = contentAsString(result)
      input(html, "entries[0].accountId") should include(s"value=\"${currentAccount.id}\"")
      input(html, "entries[0].balance") should include("value=\"owned amount\"")
      html should not include "foreign amount"
      html should not include "name=\"entries[1].accountId\""
    }

    "render an empty account list without enabling saving" in {
      mockListAccountsWithLatestBalanceBefore(validUserId, date)
      val result = controller.load().apply(submitted(date.toString, "bad"))
      status(result) shouldBe OK
      val html = contentAsString(result)
      html should not include "name=\"entries["
      headings(html) shouldBe Nil
      html should include("disabled aria-describedby=\"no-active-accounts\">Create Snapshot")
      html should include("An active account is required")
      input(html, "notes") should include("Keep these notes")
    }

    "save all balances and redirect with a success message" in {
      val data = SnapshotFormData(
        date,
        Some("Keep these notes"),
        Seq(
          SnapshotEntryData(currentAccount.id, BigDecimal("-12.34")),
          SnapshotEntryData(withoutHistory.id, BigDecimal("987.65")),
        ),
      )
      mockCreateSnapshot(validUserId, data)(SnapshotCreationResult.Saved(42L))
      val result = controller.post().apply(submitted(date.toString, "-12.34"))
      status(result) shouldBe SEE_OTHER
      redirectLocation(result) shouldBe Some(routes.SnapshotController.list().url)
      flash(result).get("success") shouldBe Some("Snapshot created.")
    }

    "reject invalid save values and keep raw inputs and notes" in {
      clearInvocations(mockSnapshotService)
      mockListAccounts(
        validUserId,
        currentAccountWithInstitution,
        models.AccountWithInstitution(withoutHistory, "Starling"),
      )
      for balance <- List("", "not-a-number", "1.234", "1000000000000") do
        val result = controller.post().apply(submitted(date.toString, balance))
        status(result) shouldBe BAD_REQUEST
        val html = contentAsString(result)
        input(html, "entries[0].balance") should include(s"value=\"$balance\"")
        input(html, "notes") should include("Keep these notes")
        headings(html) shouldBe List("Halifax", "Starling")
        html should include("class=\"error\"")
      verifyNoInteractions(mockSnapshotService)
    }

    "keep save errors attached to the correct account when account order changes" in {
      mockListAccounts(
        validUserId,
        models.AccountWithInstitution(withoutHistory, "Starling"),
        currentAccountWithInstitution,
      )
      val result = controller.post().apply(submitted(date.toString, "bad amount"))
      status(result) shouldBe BAD_REQUEST
      val html = contentAsString(result)
      input(html, "entries[0].balance") should include("value=\"987.65\"")
      input(html, "entries[1].balance") should include("value=\"bad amount\"")
      headings(html) shouldBe List("Starling", "Halifax")
      val firstField  = html.indexOf(input(html, "entries[0].balance"))
      val secondField = html.indexOf(input(html, "entries[1].balance"))
      html.substring(firstField, secondField) should not include "Real number value expected"
      html.substring(secondField) should include("Real number value expected")
    }

    "preserve date inputs and keep the calendar for empty or future save dates" in {
      mockListAccounts(
        validUserId,
        currentAccountWithInstitution,
        models.AccountWithInstitution(withoutHistory, "Starling"),
      )
      for date <- List(
          "",
          "not-a-date",
          "2026-02-30",
          LocalDate.now(ZoneId.of("Europe/London")).plusDays(1).toString,
        )
      do
        val result = controller.post().apply(submitted(date, "12.34"))
        status(result) shouldBe BAD_REQUEST
        val html = contentAsString(result)
        input(html, "date") should include(s"value=\"$date\"")
        val expectedType = if date == "not-a-date" || date == "2026-02-30" then "text" else "date"
        input(html, "date") should include(s"type=\"$expectedType\"")
        input(html, "notes") should include("Keep these notes")
        input(html, "entries[0].balance") should include("value=\"12.34\"")
    }

    "reject duplicate dates without replacing the user's inputs" in {
      val data = SnapshotFormData(
        date,
        Some("Keep these notes"),
        Seq(
          SnapshotEntryData(currentAccount.id, BigDecimal("12.34")),
          SnapshotEntryData(withoutHistory.id, BigDecimal("987.65")),
        ),
      )
      mockCreateSnapshot(validUserId, data)(SnapshotCreationResult.DuplicateDate)
      mockListAccounts(
        validUserId,
        currentAccountWithInstitution,
        models.AccountWithInstitution(withoutHistory, "Starling"),
      )
      val result = controller.post().apply(submitted(date.toString, "12.34"))
      status(result) shouldBe BAD_REQUEST
      val html = contentAsString(result)
      html should include("A snapshot already exists for this date.")
      input(html, "date") should include("type=\"date\"")
      input(html, "entries[0].balance") should include("value=\"12.34\"")
      input(html, "notes") should include("Keep these notes")
    }

    "refresh changed accounts, preserve eligible values and leave new accounts blank" in {
      val data = SnapshotFormData(
        date,
        Some("Keep these notes"),
        Seq(
          SnapshotEntryData(currentAccount.id, BigDecimal("12.34")),
          SnapshotEntryData(withoutHistory.id, BigDecimal("987.65")),
        ),
      )
      val newAccount = currentAccount.copy(id = 99L, name = "New account")
      mockCreateSnapshot(validUserId, data)(
        SnapshotCreationResult.AccountsChanged(
          List(
            models.AccountWithInstitution(newAccount, "New bank"),
            currentAccountWithInstitution,
          ),
        ),
      )
      val result = controller.post().apply(submitted(date.toString, "12.34"))
      status(result) shouldBe BAD_REQUEST
      val html = contentAsString(result)
      html should include("Active accounts have changed")
      input(html, "entries[0].balance") should include("value=\"\"")
      input(html, "entries[1].balance") should include("value=\"12.34\"")
      html should not include "Starling"
      input(html, "notes") should include("Keep these notes")
    }

    "block empty snapshots on the server as well as disabling the button" in {
      val data = SnapshotFormData(
        date,
        Some("Keep these notes"),
        Seq(
          SnapshotEntryData(currentAccount.id, BigDecimal("12.34")),
          SnapshotEntryData(withoutHistory.id, BigDecimal("987.65")),
        ),
      )
      mockCreateSnapshot(validUserId, data)(SnapshotCreationResult.NoActiveAccounts)
      val result = controller.post().apply(submitted(date.toString, "12.34"))
      status(result) shouldBe BAD_REQUEST
      contentAsString(result) should include("An active account is required")
      contentAsString(result) should not include "name=\"entries["
    }

    "reject a save without CSRF through the routed interface" in {
      val result = route(
        app,
        FakeRequest(POST, routes.AddSnapshotController.post().url)
          .withFormUrlEncodedBody("date" -> date.toString)
          .withCookies(play.api.mvc.Cookie("browser", "present"))
          .withHeaders("Cookie" -> "browser=present", "Origin" -> "https://untrusted.example"),
      ).value
      status(result) shouldBe FORBIDDEN
    }

    "require authentication on all routes" in {
      val getResult = route(app, FakeRequest(GET, routes.AddSnapshotController.get().url)).value
      status(getResult) shouldBe SEE_OTHER
      redirectLocation(getResult) shouldBe Some(routes.LogInController.get().url)
      val loadResult =
        route(app, FakeRequest(POST, routes.AddSnapshotController.load().url).withCSRFToken).value
      status(loadResult) shouldBe SEE_OTHER
      redirectLocation(loadResult) shouldBe Some(routes.LogInController.get().url)
      val saveResult =
        route(app, FakeRequest(POST, routes.AddSnapshotController.post().url).withCSRFToken).value
      status(saveResult) shouldBe SEE_OTHER
      redirectLocation(saveResult) shouldBe Some(routes.LogInController.get().url)
    }
  }
