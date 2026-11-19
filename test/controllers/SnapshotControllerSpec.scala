package controllers

import basespecs.ControllerSpec
import mocks.MockSnapshotService
import models.{SnapshotPage, SnapshotSummary}
import org.mockito.Mockito.*
import play.api.test.Helpers.*

import java.time.LocalDate

class SnapshotControllerSpec extends ControllerSpec with MockSnapshotService:
  private val controller = new SnapshotController(fakeUserAction, mockSnapshotService, mcc)
  private val date       = LocalDate.of(2026, 5, 10)
  private val rows       = List(SnapshotSummary(1L, date, BigDecimal("-12.30")))

  "SnapshotController" should {
    "normalize missing and invalid page inputs to the first page" in {
      when(mockSnapshotService.list(validUserId, 1)).thenReturn(SnapshotPage(Nil, 1, false))
      for page <- List(
          None,
          Some(""),
          Some("abc"),
          Some("0"),
          Some("-1"),
          Some("999999999999999999999"),
        )
      do
        val result = controller.list(page).apply(userRequest)
        status(result) shouldBe OK
        contentAsString(result) should include("You don't have any snapshots yet.")
      verify(mockSnapshotService, times(6)).list(validUserId, 1)
    }

    "render the requested page with totals and working actions only" in {
      when(mockSnapshotService.list(validUserId, 2)).thenReturn(SnapshotPage(rows, 2, true))
      val result = controller.list(Some("2")).apply(userRequest)
      status(result) shouldBe OK
      val html = contentAsString(result)
      html should include(date.toString)
      html should include("<td>−£12.30</td>")
      html should include("<th>Total</th>")
      html should include(s"href=\"${routes.SnapshotController.detail(1L).url}\"")
      html should include(s"href=\"${routes.SnapshotController.list(Some("1")).url}\"")
      html should include(s"href=\"${routes.SnapshotController.list(Some("3")).url}\"")
      html should include(s"href=\"${routes.AddSnapshotController.get().url}\"")
      html should not include "href=\"#\""
      html should not include ">Amend</a>"
      html should not include ">Delete</a>"
      html should not include ">View</a>"
      verify(mockSnapshotService).list(validUserId, 2)
    }

    "omit previous navigation on the first page and next navigation on the last page" in {
      when(mockSnapshotService.list(validUserId, 1)).thenReturn(SnapshotPage(rows, 1, true))
      val first = contentAsString(controller.list().apply(userRequest))
      first should not include ">Previous</a>"
      first should include(">Next</a>")

      when(mockSnapshotService.list(validUserId, 2)).thenReturn(SnapshotPage(rows, 2, false))
      val last = contentAsString(controller.list(Some("2")).apply(userRequest))
      last should include(">Previous</a>")
      last should not include ">Next</a>"
    }

    "show no navigation for empty history" in {
      when(mockSnapshotService.list(validUserId, 1)).thenReturn(SnapshotPage(Nil, 1, false))
      val html = contentAsString(controller.list().apply(userRequest))
      html should include("You don't have any snapshots yet.")
      html should not include "Snapshot pages"
      html should include("Add snapshot")
    }
  }
