package controllers

import basespecs.DbSpec
import forms.snapshots.{SnapshotEntryData, SnapshotFormData}
import implicits.Repository.*
import models.SnapshotCreationResult.Saved
import persistence.{AccountRepository, InstitutionRepository, SessionRepository, SnapshotRepository}
import play.api.mvc.Cookie
import play.api.test.FakeRequest
import play.api.test.Helpers.*

import java.time.LocalDate

class SnapshotListSpec extends DbSpec:
  private lazy val accounts     = inject[AccountRepository]
  private lazy val institutions = inject[InstitutionRepository]
  private lazy val snapshots    = inject[SnapshotRepository]
  private lazy val sessions     = inject[SessionRepository]
  private val date              = LocalDate.of(2025, 12, 31)

  private def owner(email: String): (Long, Cookie) =
    val userId = insertTestUser(email)
    val id     = sessions.insert(userId, validSession.expiresAt).execute
    (userId, Cookie("session-id", id.toString))

  private def seed(userId: Long, count: Int): Unit =
    val bank   = institutions.insert("Bank", userId).execute.value
    val first  = accounts.insert(bank, userId, "First", models.Category.LiquidCapital).execute.value
    val second = accounts.insert(bank, userId, "Second", models.Category.LiquidCapital).execute.value
    // Insert out of date order; each snapshot has more than one entry.
    for i <- (0 until count).reverse do
      snapshots
        .create(
          userId,
          SnapshotFormData(
            date.minusDays(i.toLong),
            None,
            Seq(
              SnapshotEntryData(first, BigDecimal(i) + BigDecimal("0.50")),
              SnapshotEntryData(second, BigDecimal("-0.25")),
            ),
          ),
        )
        .execute shouldBe a[Saved]
    accounts.archive(first, userId).execute
    accounts.archive(second, userId).execute
    institutions.archive(bank, userId).execute

  private def get(url: String, cookie: Cookie): String =
    val result = route(app, FakeRequest(GET, url).withCookies(cookie)).value
    status(result) shouldBe OK
    contentAsString(result)

  private def rows(html: String): List[(String, String)] =
    "<tr>\\s*<td><a href=\"[^\"]+\">([^<]+)</a></td>\\s*<td>([^<]+)</td>".r
      .findAllMatchIn(html)
      .map(m => (m.group(1), m.group(2)))
      .toList

  private def link(html: String, label: String): Option[String] =
    ("href=\"([^\"]+)\">" + label + "</a>").r.findFirstMatchIn(html).map(_.group(1))

  "Snapshot history through HTTP" should {
    "browse all owned history without duplicates and retain archived balances" in {
      val (userId, cookie) = owner("history@example.com")
      seed(userId, 45)
      val (otherUser, otherCookie) = owner("other-history@example.com")
      seed(otherUser, 1)

      val first = get(routes.SnapshotController.list().url, cookie)
      rows(first).size shouldBe 20
      link(first, "Previous") shouldBe None
      val second = get(link(first, "Next").value, cookie)
      rows(second).size shouldBe 20
      val third = get(link(second, "Next").value, cookie)
      rows(third).size shouldBe 5
      link(third, "Next") shouldBe None
      rows(get(link(third, "Previous").value, cookie)) shouldBe rows(second)
      rows(get(link(second, "Previous").value, cookie)) shouldBe rows(first)

      val allRows = rows(first) ++ rows(second) ++ rows(third)
      allRows shouldBe (0 until 45).map { i =>
        (
          date.minusDays(i.toLong).toString,
          s"£$i.25",
        )
      }.toList
      allRows.map(_._1).distinct.size shouldBe 45
      rows(get(routes.SnapshotController.list().url, otherCookie)).size shouldBe 1
      first should include(s"href=\"${routes.AddSnapshotController.get().url}\"")
      first should not include "href=\"#\""
      first should not include ">Amend</a>"
      first should not include ">Delete</a>"
      first should not include ">View</a>"
    }

    "render page one for malformed, non-positive and out-of-range routed requests" in {
      val (userId, cookie) = owner("invalid-page@example.com")
      seed(userId, 21)
      val expected = rows(get(routes.SnapshotController.list().url, cookie))
      for input <- List("abc", "", "0", "-1", "999999999999999999999", "2147483647", "3") do
        val html = get(s"/snapshots?page=$input", cookie)
        rows(html) shouldBe expected
        link(html, "Previous") shouldBe None
        link(html, "Next") should not be empty
    }

    "show empty history without pagination, including an out-of-range request" in {
      val (_, cookie) = owner("empty-history@example.com")
      for url <- List(routes.SnapshotController.list().url, "/snapshots?page=2") do
        val html = get(url, cookie)
        rows(html) shouldBe empty
        html should include("You don't have any snapshots yet.")
        html should include("Add snapshot")
        html should not include "Snapshot pages"
    }

    "preserve authentication redirects" in {
      for request <- List(
          FakeRequest(GET, routes.SnapshotController.list().url),
          FakeRequest(GET, "/snapshots?page=abc").withCookies(Cookie("session-id", "invalid")),
        )
      do
        val result = route(app, request).value
        status(result) shouldBe SEE_OTHER
        redirectLocation(result) shouldBe Some(routes.LogInController.get().url)
    }
  }
