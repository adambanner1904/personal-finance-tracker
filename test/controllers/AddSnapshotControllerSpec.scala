package controllers

import basespecs.ControllerSpec
import mocks.MockAccountService
import models.AccountWithLatestBalance
import play.api.test.Helpers.*
import play.api.test.FakeRequest
import play.api.test.CSRFTokenHelper.*
import testdata.FakeAccounts
import java.time.{LocalDate, ZoneId}

class AddSnapshotControllerSpec extends ControllerSpec with MockAccountService with FakeAccounts:
  val controller = new AddSnapshotController(fakeUserAction, mockAccountService, mcc)
  private val date = LocalDate.of(2026, 5, 10)
  private val withoutHistory = currentAccount.copy(id = 3L, name = "No history")
  private val accounts = List(
    AccountWithLatestBalance(currentAccount, "Halifax", Some(BigDecimal("123.45"))),
    AccountWithLatestBalance(withoutHistory, "Starling", None),
  )

  private def input(html: String, name: String): String =
    "<input\\b[^>]*>".r.findAllIn(html).find(_.contains(s"name=\"$name\"")).value

  private def submitted(date: String, balance: String) = fakeUserRequest(
    validSession,
    routes.AddSnapshotController.load().url,
    Some(Map(
      "date" -> date,
      "notes" -> "Keep these notes",
      "entries[0].accountId" -> currentAccount.id.toString,
      "entries[0].balance" -> balance,
      "entries[1].accountId" -> withoutHistory.id.toString,
      "entries[1].balance" -> "987.65",
    )),
  )

  "AddSnapshotController" should {
    "initially load London's today and render labelled, indexed editable amounts, blanks, CSRF, and disabled saving" in {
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
      html should include("Halifax — Current Account</label>")
      html should include("Starling — No history</label>")
      val balanceId = "id=\"([^\"]+)\"".r.findFirstMatchIn(input(html, "entries[0].balance")).value.group(1)
      html should include(s"for=\"$balanceId\"")
      input(html, "csrfToken") should not be empty
      html should include(s"action=\"${routes.AddSnapshotController.load().url}\"")
      html should include("method=\"POST\"")
      html should include("Load balances for this date")
      html should include("disabled aria-describedby=\"saving-unavailable\">Create Snapshot")
      html should include("Saving is not implemented in this slice.")
      html should not include "onchange"
      html.substring(html.indexOf("<form"), html.indexOf("</form>")) should not include "<script"
    }

    "explicitly replace old amounts, including invalid numbers, while preserving notes" in {
      for (oldBalance <- List("999.99", "not-a-number")) {
        mockListAccountsWithLatestBalanceBefore(validUserId, date, accounts*)
        val result = controller.load().apply(submitted(date.toString, oldBalance))

        status(result) shouldBe OK
        val html = contentAsString(result)
        input(html, "date") should include(s"value=\"$date\"")
        input(html, "notes") should include("value=\"Keep these notes\"")
        input(html, "entries[0].balance") should include("value=\"123.45\"")
        input(html, "entries[1].balance") should include("value=\"\"")
        html should not include "not-a-number"
      }
    }

    "preserve submitted dates, notes and raw amounts when the load date is invalid" in {
      mockListAccounts(validUserId, currentAccountWithInstitution,
        models.AccountWithInstitution(withoutHistory, "Starling"))
      for (invalidDate <- List("not-a-date", "2026-13-40", "")) {
        val result = controller.load().apply(submitted(invalidDate, "not-a-number"))

        status(result) shouldBe BAD_REQUEST
        val html = contentAsString(result)
        input(html, "date") should include(s"value=\"$invalidDate\"")
        input(html, "date") should include("type=\"text\"")
        input(html, "notes") should include("value=\"Keep these notes\"")
        input(html, "entries[0].balance") should include("value=\"not-a-number\"")
        input(html, "entries[1].balance") should include("value=\"987.65\"")
        html should include("class=\"error\"")
      }
    }

    "preserve each account's raw amount by ID when invalid-date recovery reverses account order" in {
      mockListAccounts(validUserId,
        models.AccountWithInstitution(withoutHistory, "Starling"), currentAccountWithInstitution)

      val result = controller.load().apply(submitted("not-a-date", "123.4500"))

      status(result) shouldBe BAD_REQUEST
      val html = contentAsString(result)
      input(html, "date") should include("value=\"not-a-date\"")
      input(html, "notes") should include("value=\"Keep these notes\"")
      input(html, "entries[0].accountId") should include(s"value=\"${withoutHistory.id}\"")
      input(html, "entries[0].balance") should include("value=\"987.65\"")
      input(html, "entries[1].accountId") should include(s"value=\"${currentAccount.id}\"")
      input(html, "entries[1].balance") should include("value=\"123.4500\"")
      html should include("Starling — No history</label>")
      html should include("Halifax — Current Account</label>")
      html should include("class=\"error\"")
    }

    "ignore submitted account IDs that are not in the user's eligible account list on invalid-date recovery" in {
      mockListAccounts(validUserId, currentAccountWithInstitution)
      val request = fakeUserRequest(validSession, routes.AddSnapshotController.load().url, Some(Map(
        "date" -> "not-a-date",
        "notes" -> "Keep these notes",
        "entries[0].accountId" -> "999",
        "entries[0].balance" -> "foreign amount",
        "entries[1].accountId" -> currentAccount.id.toString,
        "entries[1].balance" -> "owned amount",
      )))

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
      html should include("disabled aria-describedby=\"saving-unavailable\">Create Snapshot")
      input(html, "notes") should include("Keep these notes")
    }

    "require authentication on both routes" in {
      val getResult = route(app, FakeRequest(GET, routes.AddSnapshotController.get().url)).value
      status(getResult) shouldBe SEE_OTHER
      redirectLocation(getResult) shouldBe Some(routes.LogInController.get().url)
      val loadResult = route(app, FakeRequest(POST, routes.AddSnapshotController.load().url).withCSRFToken).value
      status(loadResult) shouldBe SEE_OTHER
      redirectLocation(loadResult) shouldBe Some(routes.LogInController.get().url)
    }
  }
